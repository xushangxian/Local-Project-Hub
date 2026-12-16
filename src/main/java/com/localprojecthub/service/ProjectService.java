package com.localprojecthub.service;

import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.ProjectDirectoryDao;
import com.localprojecthub.dao.ProjectTypeDao;
import com.localprojecthub.dao.TechStackDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectDetail;
import com.localprojecthub.model.ProjectDirectory;
import com.localprojecthub.model.ProjectType;
import com.localprojecthub.model.TechStack;
import com.localprojecthub.model.enums.ProjectStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 项目业务服务：在 DAO 之上施加业务规则（架构文档 3.3，设计文档 4.3/7.5）。
 *
 * <p>关键规则：</p>
 * <ul>
 *   <li>项目名称必填、进度值 0–100；</li>
 *   <li>状态变为 COMPLETED 时自动填写 actual_end_date（允许用户后续修改）；</li>
 *   <li>重新进入 IN_PROGRESS 时保留原 actual_end_date；</li>
 *   <li>逻辑删除/恢复通过 DAO 完成，恢复不自动恢复子记录；</li>
 *   <li>阶段二：项目性质/技术栈分类、带技术栈的事务创建与更新、项目详情聚合。</li>
 * </ul>
 */
public class ProjectService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(ProjectService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final ProjectDao projectDao;
    private final ProjectTypeDao typeDao;
    private final TechStackDao techStackDao;
    private final ProjectDirectoryDao dirDao;

    public ProjectService(DatabaseManager db) {
        super(db);
        this.projectDao = new ProjectDao(db);
        this.typeDao = new ProjectTypeDao(db);
        this.techStackDao = new TechStackDao(db);
        this.dirDao = new ProjectDirectoryDao(db);
    }

    /** 供测试或特殊场景注入自定义 DAO。 */
    public ProjectService(DatabaseManager db, ProjectDao projectDao) {
        super(db);
        this.projectDao = projectDao;
        this.typeDao = new ProjectTypeDao(db);
        this.techStackDao = new TechStackDao(db);
        this.dirDao = new ProjectDirectoryDao(db);
    }

    // ===== 基础 CRUD（第一阶段契约，保持不变）=====

    public long create(Project project) {
        validate(project);
        applyStatusRule(project);
        long id = projectDao.insert(project);
        log.info("创建项目: id={}, name={}", id, project.getProjectName());
        return id;
    }

    public boolean update(Project project) {
        validate(project);
        applyStatusRule(project);
        return projectDao.update(project) > 0;
    }

    public Project getById(long id) {
        Project p = projectDao.findById(id);
        if (p == null) {
            throw new AppException("项目不存在或已被删除: id=" + id);
        }
        return p;
    }

    public List<Project> listAll() {
        return projectDao.findAll();
    }

    public List<Project> listByStatus(ProjectStatus status) {
        return projectDao.findByStatus(status);
    }

    /**
     * 项目搜索 / 筛选 / 排序（SRS FR-LIST-001~003）。
     *
     * @param keyword 关键字（匹配项目名称或描述，空/null 表示不过滤）
     * @param status  状态筛选（null 表示全部）
     * @param sortKey 排序：updatedAt_desc（默认）、name_asc、progress_desc、createdAt_desc
     * @return 同一份项目数据经筛选排序后的列表（卡片/表格共用）
     */
    public List<Project> searchProjects(String keyword, ProjectStatus status, String sortKey) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        List<Project> result = new java.util.ArrayList<>();
        for (Project p : projectDao.findAll()) {
            if (status != null && p.getStatus() != status) {
                continue;
            }
            if (!kw.isEmpty()) {
                String name = p.getProjectName() == null ? "" : p.getProjectName().toLowerCase();
                String desc = p.getDescription() == null ? "" : p.getDescription().toLowerCase();
                if (!name.contains(kw) && !desc.contains(kw)) {
                    continue;
                }
            }
            result.add(p);
        }
        String sort = sortKey == null ? "updatedAt_desc" : sortKey;
        switch (sort) {
            case "name_asc" -> result.sort(java.util.Comparator.comparing(
                    p -> p.getProjectName() == null ? "" : p.getProjectName(),
                    String.CASE_INSENSITIVE_ORDER));
            case "progress_desc" -> result.sort(java.util.Comparator.comparingDouble(
                    Project::getDisplayProgress).reversed());
            case "createdAt_desc" -> result.sort(java.util.Comparator.comparing(
                    (Project p) -> p.getCreatedAt() == null ? "" : p.getCreatedAt()).reversed());
            default -> result.sort(java.util.Comparator.comparing(
                    (Project p) -> p.getUpdatedAt() == null ? "" : p.getUpdatedAt()).reversed());
        }
        return result;
    }

    /** 删除项目（逻辑删除），保留关联数据。 */
    public boolean delete(long id) {
        return projectDao.softDelete(id) > 0;
    }

    /** 恢复项目；子记录的逻辑删除状态保持不变。 */
    public boolean restore(long id) {
        return projectDao.restore(id) > 0;
    }

    // ===== 阶段二：分类与详情 =====

    /** 事务创建项目并绑定技术栈：项目与技术栈关联要么全成功要么全回滚。 */
    public long createWithTechStacks(Project project, List<Long> techStackIds) {
        validate(project);
        validateTechStackIds(techStackIds);
        applyStatusRule(project);
        long id = db.inTransaction(conn -> {
            long newId = projectDao.insertOn(conn, project);
            techStackDao.replaceProjectTechStacksOn(conn, newId, techStackIds);
            return newId;
        });
        log.info("创建项目(含技术栈): id={}, name={}, stacks={}", id, project.getProjectName(), techStackIds);
        return id;
    }

    /** 事务更新项目基本信息与技术栈关联。 */
    public boolean updateWithTechStacks(Project project, List<Long> techStackIds) {
        validate(project);
        validateTechStackIds(techStackIds);
        applyStatusRule(project);
        boolean ok = db.inTransaction(conn -> {
            int rows = projectDao.updateOn(conn, project);
            if (rows == 0) {
                return false;
            }
            techStackDao.replaceProjectTechStacksOn(conn, project.getId(), techStackIds);
            return true;
        });
        return ok;
    }

    /** 项目详情聚合：主体 + 技术栈 + 目录。 */
    public ProjectDetail getDetail(long id) {
        Project p = getById(id);
        ProjectDetail detail = new ProjectDetail(p);
        detail.getTechStacks().addAll(techStackDao.findByProject(id));
        detail.getDirectories().addAll(dirDao.findByProject(id));
        return detail;
    }

    public List<ProjectType> listProjectTypes() {
        return typeDao.findAll();
    }

    public List<TechStack> listTechStacks() {
        return techStackDao.findAll();
    }

    public List<TechStack> getTechStacksOf(long projectId) {
        return techStackDao.findByProject(projectId);
    }

    /** 校验项目性质存在（若指定）。 */
    public void validateProjectType(Long typeId) {
        if (typeId == null) {
            return;
        }
        if (typeDao.findById(typeId) == null) {
            throw new AppException("项目性质不存在: id=" + typeId);
        }
    }

    // ===== 内部规则 =====

    private void validate(Project p) {
        requireNonBlank(p.getProjectName(), "项目名称");
        requireProgressInRange(p.getAutoProgress(), "自动进度");
        requireProgressInRange(p.getManualProgress(), "手动进度");
    }

    private void validateTechStackIds(List<Long> techStackIds) {
        if (techStackIds == null || techStackIds.isEmpty()) {
            return;
        }
        // 关联表有外键约束；此处一次查询提前校验，给出更友好的错误
        List<Long> validIds = techStackDao.findAll().stream().map(TechStack::getId).toList();
        for (Long id : techStackIds) {
            if (!validIds.contains(id)) {
                throw new AppException("技术栈不存在: id=" + id);
            }
        }
    }

    /** 状态变为 COMPLETED 时自动填写完成日期；重新进入进行中时保留原值。 */
    private void applyStatusRule(Project p) {
        if (p.getStatus() == ProjectStatus.COMPLETED && p.getActualEndDate() == null) {
            p.setActualEndDate(TS.format(LocalDateTime.now()));
        }
    }

    public ProjectDao getProjectDao() {
        return projectDao;
    }
}
