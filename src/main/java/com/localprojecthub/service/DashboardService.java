package com.localprojecthub.service;

import com.localprojecthub.dao.AiSuggestionDao;
import com.localprojecthub.dao.DevelopmentLogDao;
import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.ProjectMaterialDao;
import com.localprojecthub.dao.TaskDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.ProjectMaterial;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.ProjectStatus;

import java.util.List;

/**
 * 首页仪表盘聚合服务（SRS FR-DASH-001~006）。
 *
 * <p>只读查询，不写数据。统计口径：项目总数/进行中/已完成/已暂停数量基于未删除项目；
 * 近期项目按 updated_at 倒序；待办任务按截止日期升序（空值靠后）；最近资料按创建时间倒序。</p>
 */
public class DashboardService extends BaseService {

    private final ProjectDao projectDao;
    private final TaskDao taskDao;
    private final DevelopmentLogDao logDao;
    private final ProjectMaterialDao materialDao;
    private final AiSuggestionDao aiSuggestionDao;

    public DashboardService(DatabaseManager db) {
        super(db);
        this.projectDao = new ProjectDao(db);
        this.taskDao = new TaskDao(db);
        this.logDao = new DevelopmentLogDao(db);
        this.materialDao = new ProjectMaterialDao(db);
        this.aiSuggestionDao = new AiSuggestionDao(db);
    }

    /** 首页统计数字（与数据库实际数据一致）。 */
    public DashboardStats getStats() {
        DashboardStats s = new DashboardStats();
        s.totalProjects = projectDao.countAll();
        s.inProgressProjects = projectDao.countByStatus(ProjectStatus.IN_PROGRESS);
        s.completedProjects = projectDao.countByStatus(ProjectStatus.COMPLETED);
        s.pausedProjects = projectDao.countByStatus(ProjectStatus.PAUSED);
        s.notStartedProjects = projectDao.countByStatus(ProjectStatus.NOT_STARTED);
        s.pendingAiSuggestions = aiSuggestionDao.countPending();
        return s;
    }

    /** 近期项目（按更新时间倒序）。 */
    public List<Project> listRecentProjects(int limit) {
        return projectDao.findRecent(limit);
    }

    /** 全部项目的进度列表（按状态、更新时间排序）。 */
    public List<Project> listProjectProgress() {
        return projectDao.findAll();
    }

    /** 最近开发记录（跨项目，按记录时间倒序）。 */
    public List<DevelopmentLog> listRecentLogs(int limit) {
        return logDao.findRecent(limit);
    }

    /** 待完成任务与近期截止（跨项目，按截止日期升序、空值靠后）。 */
    public List<Task> listPendingTasks(int limit) {
        return taskDao.findPendingAll(limit);
    }

    /** 最近添加的资料（跨项目，按创建时间倒序）。 */
    public List<ProjectMaterial> listRecentMaterials(int limit) {
        return materialDao.findRecent(limit);
    }

    /** 首页统计数据结构。 */
    public static class DashboardStats {
        public long totalProjects;
        public long inProgressProjects;
        public long completedProjects;
        public long pausedProjects;
        public long notStartedProjects;
        public long pendingAiSuggestions;
    }
}
