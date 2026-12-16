package com.localprojecthub.service;

import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.Project;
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
 *   <li>逻辑删除/恢复通过 DAO 完成，恢复不自动恢复子记录。</li>
 * </ul>
 */
public class ProjectService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(ProjectService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final ProjectDao projectDao;

    public ProjectService(DatabaseManager db) {
        super(db);
        this.projectDao = new ProjectDao(db);
    }

    /** 供测试或特殊场景注入自定义 DAO。 */
    public ProjectService(DatabaseManager db, ProjectDao projectDao) {
        super(db);
        this.projectDao = projectDao;
    }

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

    /** 删除项目（逻辑删除），保留关联数据。 */
    public boolean delete(long id) {
        return projectDao.softDelete(id) > 0;
    }

    /** 恢复项目；子记录的逻辑删除状态保持不变。 */
    public boolean restore(long id) {
        return projectDao.restore(id) > 0;
    }

    private void validate(Project p) {
        requireNonBlank(p.getProjectName(), "项目名称");
        requireProgressInRange(p.getAutoProgress(), "自动进度");
        requireProgressInRange(p.getManualProgress(), "手动进度");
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
