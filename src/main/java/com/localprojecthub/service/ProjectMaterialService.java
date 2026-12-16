package com.localprojecthub.service;

import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.ProjectMaterialDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectMaterial;
import com.localprojecthub.model.enums.AvailabilityStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Desktop;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;

/**
 * 项目资料服务（数据库设计文档 4.13，SRS FR-FILE-001~004）。
 *
 * <p>关键规则：</p>
 * <ul>
 *   <li>只记录外部文件路径，不复制、不移动原始文件；</li>
 *   <li>路径校验只对用户已保存的明确路径调用 Files，不扫描磁盘、不猜路径；</li>
 *   <li>路径失效只更新 availability_status=MISSING，不删除记录；</li>
 *   <li>删除资料记录只删数据库记录，绝不删除原始文件；</li>
 *   <li>打开资料调用 Windows 默认程序（Desktop.open），失败给出明确提示。</li>
 * </ul>
 */
public class ProjectMaterialService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(ProjectMaterialService.class);

    private final ProjectMaterialDao materialDao;
    private final ProjectDao projectDao;

    public ProjectMaterialService(DatabaseManager db) {
        super(db);
        this.materialDao = new ProjectMaterialDao(db);
        this.projectDao = new ProjectDao(db);
    }

    public long create(ProjectMaterial m) {
        validate(m);
        requireProjectExists(m.getProjectId());
        if (m.getAvailabilityStatus() == null) {
            m.setAvailabilityStatus(AvailabilityStatus.UNKNOWN);
        }
        long id = materialDao.insert(m);
        log.info("创建资料记录: id={}, projectId={}, name={}", id, m.getProjectId(), m.getMaterialName());
        return id;
    }

    public boolean update(ProjectMaterial m) {
        validate(m);
        return materialDao.update(m) > 0;
    }

    public ProjectMaterial getById(long id) {
        ProjectMaterial m = materialDao.findById(id);
        if (m == null) {
            throw new AppException("资料记录不存在: id=" + id);
        }
        return m;
    }

    public List<ProjectMaterial> listByProject(long projectId) {
        return materialDao.findByProject(projectId);
    }

    /**
     * 校验单条资料路径并回写可用性状态（AVAILABLE / MISSING）。
     * 只检查明确保存的路径，不扫描目录。返回校验后的状态。
     */
    public AvailabilityStatus checkPath(long id) {
        ProjectMaterial m = getById(id);
        AvailabilityStatus status = probe(m.getMaterialPath());
        materialDao.updateAvailability(id, status);
        m.setAvailabilityStatus(status);
        return status;
    }

    /** 批量校验某项目全部资料路径。 */
    public void checkAllPaths(long projectId) {
        for (ProjectMaterial m : materialDao.findByProject(projectId)) {
            AvailabilityStatus status = probe(m.getMaterialPath());
            if (status != m.getAvailabilityStatus()) {
                materialDao.updateAvailability(m.getId(), status);
            }
        }
    }

    /**
     * 删除资料记录（只删数据库记录，不删除原始文件）。
     */
    public boolean delete(long id) {
        return materialDao.delete(id) > 0;
    }

    /**
     * 用 Windows 默认程序打开资料文件。
     *
     * @return 是否成功发起打开
     * @throws AppException 路径失效或系统不支持打开时抛出明确提示
     */
    public boolean open(long id) {
        ProjectMaterial m = getById(id);
        Path path = toPath(m.getMaterialPath());
        if (!Files.exists(path)) {
            // 顺手把状态标记为 MISSING，但不删记录
            materialDao.updateAvailability(id, AvailabilityStatus.MISSING);
            throw new AppException("资料文件不存在或无法访问：" + m.getMaterialPath());
        }
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            throw new AppException("当前环境不支持调用系统默认程序打开文件");
        }
        try {
            Desktop.getDesktop().open(new File(m.getMaterialPath()));
            return true;
        } catch (Exception e) {
            throw new AppException("打开资料失败：" + e.getMessage());
        }
    }

    private AvailabilityStatus probe(String pathStr) {
        if (pathStr == null || pathStr.isBlank()) {
            return AvailabilityStatus.MISSING;
        }
        try {
            Path path = Path.of(pathStr);
            return (Files.exists(path) && Files.isReadable(path))
                    ? AvailabilityStatus.AVAILABLE : AvailabilityStatus.MISSING;
        } catch (InvalidPathException e) {
            return AvailabilityStatus.MISSING;
        }
    }

    private Path toPath(String pathStr) {
        try {
            return Path.of(pathStr);
        } catch (InvalidPathException | NullPointerException e) {
            throw new AppException("资料路径格式非法：" + pathStr);
        }
    }

    private void validate(ProjectMaterial m) {
        requireNonBlank(m.getMaterialName(), "资料名称");
        requireNonBlank(m.getMaterialPath(), "资料路径");
        if (m.getProjectId() <= 0) {
            throw new AppException("资料必须属于一个项目");
        }
        if (m.getMaterialType() == null) {
            throw new AppException("资料类型不能为空");
        }
    }

    private void requireProjectExists(long projectId) {
        Project p = projectDao.findById(projectId);
        if (p == null) {
            throw new AppException("项目不存在或已被删除: id=" + projectId);
        }
    }
}
