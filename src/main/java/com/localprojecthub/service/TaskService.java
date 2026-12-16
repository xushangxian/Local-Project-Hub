package com.localprojecthub.service;

import com.localprojecthub.dao.TaskDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.Task;
import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.model.enums.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 任务业务服务（数据库设计文档 4.6、开发实施计划阶段 3）。
 *
 * <p>关键规则：</p>
 * <ul>
 *   <li>任务必须属于一个存在的未删除项目，名称非空；</li>
 *   <li>状态变为 COMPLETED 时自动记录 completed_at；重新进入非完成态时清空；</li>
 *   <li>已取消/已删除任务不参与进度与里程碑统计——由数据库触发器和关联查询保证；</li>
 *   <li>进度由触发器自动重算，本服务不手动维护 auto_progress。</li>
 * </ul>
 */
public class TaskService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final TaskDao taskDao;
    private final ProjectDao projectDao;

    public TaskService(DatabaseManager db) {
        super(db);
        this.taskDao = new TaskDao(db);
        this.projectDao = new ProjectDao(db);
    }

    public long create(Task task) {
        validate(task);
        requireProjectExists(task.getProjectId());
        applyStatusRule(task);
        long id = taskDao.insert(task);
        log.info("创建任务: id={}, projectId={}, title={}", id, task.getProjectId(), task.getTitle());
        return id;
    }

    public boolean update(Task task) {
        validate(task);
        applyStatusRule(task);
        return taskDao.update(task) > 0;
    }

    public Task getById(long id) {
        Task t = taskDao.findById(id);
        if (t == null) {
            throw new AppException("任务不存在或已被删除: id=" + id);
        }
        return t;
    }

    public List<Task> listByProject(long projectId) {
        return taskDao.findByProject(projectId);
    }

    public List<Task> listByProjectAndStatus(long projectId, TaskStatus status) {
        return taskDao.findByProjectAndStatus(projectId, status);
    }

    /** 完成任务：用户确认后置为 COMPLETED。 */
    public boolean complete(long id) {
        Task t = getById(id);
        t.setStatus(TaskStatus.COMPLETED);
        applyStatusRule(t); // 记录 completed_at
        return taskDao.update(t) > 0;
    }

    /** 取消任务：置 CANCELLED，不参与进度。 */
    public boolean cancel(long id) {
        Task t = taskDao.findById(id);
        if (t == null) {
            return false;
        }
        t.setStatus(TaskStatus.CANCELLED);
        return taskDao.update(t) > 0;
    }

    /** 重新开始：回到 IN_PROGRESS 并清空完成时间。 */
    public boolean reopen(long id) {
        Task t = taskDao.findById(id);
        if (t == null) {
            return false;
        }
        t.setStatus(TaskStatus.IN_PROGRESS);
        t.setCompletedAt(null);
        return taskDao.update(t) > 0;
    }

    /** 逻辑删除（触发器自动重算进度）。 */
    public boolean delete(long id) {
        return taskDao.softDelete(id) > 0;
    }

    /** 恢复任务；状态不变，触发器按当前状态重新纳入进度。 */
    public boolean restore(long id) {
        return taskDao.restore(id) > 0;
    }

    private void validate(Task t) {
        requireNonBlank(t.getTitle(), "任务名称");
        if (t.getProjectId() <= 0) {
            throw new AppException("任务必须属于一个项目");
        }
    }

    private void requireProjectExists(long projectId) {
        Project p = projectDao.findById(projectId);
        if (p == null) {
            throw new AppException("项目不存在或已被删除: id=" + projectId);
        }
    }

    /** COMPLETED 记录完成时间；非完成态清空，避免状态与完成时间不一致。 */
    private void applyStatusRule(Task t) {
        if (t.getStatus() == TaskStatus.COMPLETED) {
            if (t.getCompletedAt() == null) {
                t.setCompletedAt(TS.format(LocalDateTime.now()));
            }
        } else {
            t.setCompletedAt(null);
        }
    }

    public TaskDao getTaskDao() {
        return taskDao;
    }
}
