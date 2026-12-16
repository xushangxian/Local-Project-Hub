package com.localprojecthub.service;

import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.ProjectDirectoryDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectDirectory;
import com.localprojecthub.model.ReadmeContent;
import com.localprojecthub.model.enums.AvailabilityStatus;
import com.localprojecthub.model.enums.UsageType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;

/**
 * 项目目录管理服务（功能结构文档 3.2.3 / 3.2.4，数据库设计文档 7.2）。
 *
 * <p>关键业务规则：</p>
 * <ul>
 *   <li>一个项目可关联多个目录，但最多一个主目录；设置主目录用事务保证"清旧→设新→更新项目"原子性；</li>
 *   <li>移除目录关联只删数据库记录，绝不动磁盘原始目录（设计文档 4.5 / 2.5）；</li>
 *   <li>有效性检查只针对用户明确给定的路径调用 Files.exists，不扫描磁盘、不猜测路径；</li>
 *   <li>路径失效只更新 availability_status，不删除记录，由用户手动重新关联；</li>
 *   <li>README 第一版优先从主目录读取，区分 FOUND/NOT_FOUND/ERROR 三种展示。</li>
 * </ul>
 */
public class ProjectDirectoryService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(ProjectDirectoryService.class);
    /** README 展示的大小上限，防止超大文件撑爆界面（实现层参数，取保守值）。 */
    private static final long README_MAX_BYTES = 2L * 1024 * 1024;
    private static final String README_FILE = "README.md";

    private final ProjectDirectoryDao dirDao;
    private final ProjectDao projectDao;

    public ProjectDirectoryService(DatabaseManager db) {
        super(db);
        this.dirDao = new ProjectDirectoryDao(db);
        this.projectDao = new ProjectDao(db);
    }

    /** 添加目录。新目录默认为 UNKNOWN（未检查），可随后显式检查有效性。 */
    public long addDirectory(long projectId, String name, String path, UsageType usageType) {
        requireProjectExists(projectId);
        requireNonBlank(name, "目录名称");
        validatePathText(path);
        ProjectDirectory d = new ProjectDirectory();
        d.setProjectId(projectId);
        d.setDirectoryName(name);
        d.setDirectoryPath(path);
        d.setUsageType(usageType == null ? UsageType.OTHER : usageType);
        d.setAvailabilityStatus(AvailabilityStatus.UNKNOWN);
        long id = dirDao.insert(d);
        log.info("添加目录: id={}, projectId={}, path={}", id, projectId, path);
        return id;
    }

    /** 修改目录信息（名称/用途）；路径变更请走 relocate。 */
    public boolean updateDirectory(long id, String name, UsageType usageType) {
        ProjectDirectory d = requireDirectory(id);
        requireNonBlank(name, "目录名称");
        d.setDirectoryName(name);
        d.setUsageType(usageType == null ? d.getUsageType() : usageType);
        return dirDao.update(d) > 0;
    }

    /**
     * 重新关联路径：更新路径并按新路径重新检查有效性。
     * 只更新状态，不删除记录、不动磁盘（设计文档 2.5）。
     */
    public boolean relocate(long id, String name, String newPath, UsageType usageType) {
        ProjectDirectory d = requireDirectory(id);
        requireNonBlank(name, "目录名称");
        validatePathText(newPath);
        AvailabilityStatus status = probePath(newPath);
        boolean ok = dirDao.updateAvailability(id, status) > 0;
        if (ok) {
            // updateAvailability 已更新时间；再更新名称/用途/路径
            d.setDirectoryName(name);
            d.setDirectoryPath(newPath);
            d.setUsageType(usageType == null ? d.getUsageType() : usageType);
            d.setAvailabilityStatus(status);
            dirDao.update(d);
            log.info("重新关联目录: id={}, newPath={}, status={}", id, newPath, status);
        }
        return ok;
    }

    /**
     * 移除目录关联：物理删除记录，磁盘文件不动。
     * 若移除的是主目录，在同一事务中清空 projects.main_directory_id（设计文档 7.2 的一致性）。
     */
    public boolean removeDirectory(long id) {
        ProjectDirectory d = requireDirectory(id);
        long projectId = d.getProjectId();
        boolean wasMain = d.isMain();
        return db.inTransaction(conn -> {
            int deleted = dirDao.deleteOn(conn, id);
            if (deleted > 0 && wasMain) {
                projectDao.updateMainDirectoryIdOn(conn, projectId, null);
            }
            return deleted > 0;
        });
    }

    /**
     * 设置主目录：事务内完成"确认归属 → 清旧标记 → 设新标记 → 更新项目ID"（设计文档 7.2）。
     */
    public boolean setMainDirectory(long directoryId) {
        ProjectDirectory target = requireDirectory(directoryId);
        long projectId = target.getProjectId();
        requireProjectExists(projectId);
        return db.inTransaction(conn -> {
            // 事务内再次确认目录仍存在且归属正确，避免并发下被移除
            ProjectDirectory current = dirDao.findByIdOn(conn, directoryId);
            if (current == null) {
                throw new AppException("目录不存在或已被移除: id=" + directoryId);
            }
            dirDao.clearMainFlagsOn(conn, projectId);
            int set = dirDao.setMainFlagOn(conn, directoryId);
            if (set == 0) {
                throw new AppException("设置主目录失败: id=" + directoryId);
            }
            projectDao.updateMainDirectoryIdOn(conn, projectId, directoryId);
            return true;
        });
    }

    /** 检查单个目录有效性：只针对已保存的明确路径调用 Files.exists，不扫描磁盘。 */
    public AvailabilityStatus checkAvailability(long id) {
        ProjectDirectory d = requireDirectory(id);
        AvailabilityStatus status = probePath(d.getDirectoryPath());
        dirDao.updateAvailability(id, status);
        log.debug("检查目录有效性: id={}, status={}", id, status);
        return status;
    }

    /** 检查项目全部目录有效性。 */
    public void checkAllForProject(long projectId) {
        for (ProjectDirectory d : dirDao.findByProject(projectId)) {
            dirDao.updateAvailability(d.getId(), probePath(d.getDirectoryPath()));
        }
    }

    public List<ProjectDirectory> listByProject(long projectId) {
        return dirDao.findByProject(projectId);
    }

    public ProjectDirectory getMainDirectory(long projectId) {
        return dirDao.findMainByProject(projectId);
    }

    public ProjectDirectory getById(long id) {
        return requireDirectory(id);
    }

    /**
     * 读取主目录 README.md。不存在返回 notFound，超大或读取异常返回 error，
     * 均不抛出到界面层（界面据此展示空状态/错误提示）。
     */
    public ReadmeContent readMainReadme(long projectId) {
        ProjectDirectory main = dirDao.findMainByProject(projectId);
        if (main == null) {
            return ReadmeContent.notFound(null);
        }
        Path readme;
        try {
            readme = Path.of(main.getDirectoryPath(), README_FILE);
        } catch (InvalidPathException e) {
            return ReadmeContent.error("主目录路径格式无效，无法读取 README", main.getDirectoryPath());
        }
        if (!Files.isRegularFile(readme)) {
            return ReadmeContent.notFound(readme.toString());
        }
        try {
            long size = Files.size(readme);
            if (size > README_MAX_BYTES) {
                return ReadmeContent.error("README.md 超过 " + (README_MAX_BYTES / 1024 / 1024) +
                        " MB，暂不展示", readme.toString());
            }
            String content = Files.readString(readme, StandardCharsets.UTF_8);
            return ReadmeContent.found(content, readme.toString());
        } catch (IOException | RuntimeException e) {
            log.warn("读取 README 失败: {}", readme, e);
            return ReadmeContent.error("读取 README.md 失败: " + e.getMessage(), readme.toString());
        }
    }

    /** 在系统文件管理器中打开目录。路径失效时给出明确异常，界面可提示重新关联。 */
    public void openInDesktop(long id) {
        ProjectDirectory d = requireDirectory(id);
        Path path;
        try {
            path = Path.of(d.getDirectoryPath());
        } catch (InvalidPathException e) {
            throw new AppException("目录路径格式无效: " + d.getDirectoryPath());
        }
        if (!Files.isDirectory(path)) {
            throw new AppException("目录不存在或已失效，请重新关联: " + d.getDirectoryPath());
        }
        try {
            if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                throw new AppException("当前环境不支持打开系统文件管理器");
            }
            Desktop.getDesktop().open(path.toFile());
        } catch (IOException e) {
            throw new AppException("打开目录失败: " + e.getMessage());
        }
    }

    private void requireProjectExists(long projectId) {
        Project p = projectDao.findById(projectId);
        if (p == null) {
            throw new AppException("项目不存在或已被删除: id=" + projectId);
        }
    }

    private ProjectDirectory requireDirectory(long id) {
        ProjectDirectory d = dirDao.findById(id);
        if (d == null) {
            throw new AppException("目录记录不存在: id=" + id);
        }
        return d;
    }

    /** 检查明确给定的路径：存在且为目录→AVAILABLE，否则 MISSING。不做任何搜索。 */
    private AvailabilityStatus probePath(String pathText) {
        if (pathText == null || pathText.isBlank()) {
            return AvailabilityStatus.MISSING;
        }
        try {
            return Files.isDirectory(Path.of(pathText))
                    ? AvailabilityStatus.AVAILABLE : AvailabilityStatus.MISSING;
        } catch (InvalidPathException e) {
            return AvailabilityStatus.MISSING;
        }
    }

    /** 路径文本的基本格式校验（不检查是否存在——那属于有效性检查）。 */
    private void validatePathText(String path) {
        requireNonBlank(path, "目录路径");
        try {
            Path.of(path);
        } catch (InvalidPathException e) {
            throw new AppException("目录路径格式无效: " + path);
        }
    }

    public ProjectDirectoryDao getDirDao() {
        return dirDao;
    }
}
