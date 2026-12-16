package com.localprojecthub.service;

import com.localprojecthub.dao.MilestoneDao;
import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.TaskDao;
import com.localprojecthub.dao.TaskMilestoneRelationDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.Milestone;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.MilestoneStatus;
import com.localprojecthub.model.enums.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 里程碑业务服务（设计文档 4.7、2.6，审查报告 C-07）。
 *
 * <p>核心规则：</p>
 * <ul>
 *   <li>里程碑完成必须由用户手动确认，任务全部完成只提示检查阶段成果，绝不自动完成；</li>
 *   <li>里程碑与任务多对多关联、同一关系不重复；删除/取消任务不删除关联；</li>
 *   <li>已删除与已取消任务不计入里程碑有效任务统计，恢复后按当前状态重新纳入；</li>
 *   <li>里程碑不参与自动进度公式。</li>
 * </ul>
 */
public class MilestoneService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(MilestoneService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final MilestoneDao milestoneDao;
    private final TaskMilestoneRelationDao relationDao;
    private final ProjectDao projectDao;
    private final TaskDao taskDao;

    public MilestoneService(DatabaseManager db) {
        super(db);
        this.milestoneDao = new MilestoneDao(db);
        this.relationDao = new TaskMilestoneRelationDao(db);
        this.projectDao = new ProjectDao(db);
        this.taskDao = new TaskDao(db);
    }

    public long create(Milestone m) {
        validate(m);
        requireProjectExists(m.getProjectId());
        applyStatusRule(m);
        long id = milestoneDao.insert(m);
        log.info("创建里程碑: id={}, projectId={}, name={}", id, m.getProjectId(), m.getMilestoneName());
        return id;
    }

    public boolean update(Milestone m) {
        validate(m);
        applyStatusRule(m);
        return milestoneDao.update(m) > 0;
    }

    public Milestone getById(long id) {
        Milestone m = milestoneDao.findById(id);
        if (m == null) {
            throw new AppException("里程碑不存在: id=" + id);
        }
        return m;
    }

    public List<Milestone> listByProject(long projectId) {
        return milestoneDao.findByProject(projectId);
    }

    /**
     * 手动确认完成里程碑（审查报告 C-07：任务全完成不自动完成里程碑）。
     * 这是唯一能将里程碑置为 COMPLETED 的入口。
     */
    public boolean complete(long id) {
        Milestone m = getById(id);
        if (m.getStatus() == MilestoneStatus.COMPLETED) {
            return true;
        }
        m.setStatus(MilestoneStatus.COMPLETED);
        applyStatusRule(m);
        return milestoneDao.update(m) > 0;
    }

    /** 将里程碑切换为进行中（清空完成时间）。 */
    public boolean start(long id) {
        Milestone m = getById(id);
        m.setStatus(MilestoneStatus.IN_PROGRESS);
        m.setCompletedAt(null);
        return milestoneDao.update(m) > 0;
    }

    /** 取消里程碑。 */
    public boolean cancel(long id) {
        Milestone m = getById(id);
        m.setStatus(MilestoneStatus.CANCELLED);
        m.setCompletedAt(null);
        return milestoneDao.update(m) > 0;
    }

    /**
     * 阶段成果检查提示：仅当存在有效任务且全部完成时返回 true。
     * 注意：只提示，不自动完成里程碑（由调用方决定是否展示提示）。
     */
    public boolean isStageReady(long milestoneId) {
        long total = milestoneDao.countEffectiveTasks(milestoneId);
        if (total == 0) {
            return false;
        }
        return milestoneDao.countEffectiveDoneTasks(milestoneId) == total;
    }

    /** 里程碑的有效任务统计摘要。 */
    public MilestoneStats getStats(long milestoneId) {
        MilestoneStats s = new MilestoneStats();
        s.milestone = getById(milestoneId);
        s.effectiveTotal = milestoneDao.countEffectiveTasks(milestoneId);
        s.effectiveDone = milestoneDao.countEffectiveDoneTasks(milestoneId);
        s.stageReady = s.effectiveTotal > 0 && s.effectiveDone == s.effectiveTotal;
        return s;
    }

    /** 设置里程碑关联的任务（事务内先清后建，去重由 INSERT OR IGNORE 保证）。 */
    public void setTasks(long milestoneId, List<Long> taskIds) {
        Milestone m = getById(milestoneId);
        db.inTransaction(conn -> {
            // 校验任务归属与存在
            if (taskIds != null) {
                for (Long taskId : taskIds) {
                    Task t = taskDao.findById(taskId);
                    if (t == null) {
                        throw new AppException("任务不存在或已删除: id=" + taskId);
                    }
                    if (t.getProjectId() != m.getProjectId()) {
                        throw new AppException("任务与里程碑不属于同一项目: taskId=" + taskId);
                    }
                }
            }
            relationDao.replaceTasksOn(conn, milestoneId, taskIds);
            return null;
        });
    }

    /** 关联单个任务（去重）。 */
    public boolean linkTask(long milestoneId, long taskId) {
        Milestone m = getById(milestoneId);
        Task t = taskDao.findById(taskId);
        if (t == null) {
            throw new AppException("任务不存在或已删除: id=" + taskId);
        }
        if (t.getProjectId() != m.getProjectId()) {
            throw new AppException("任务与里程碑不属于同一项目");
        }
        return relationDao.link(milestoneId, taskId);
    }

    public boolean unlinkTask(long milestoneId, long taskId) {
        return relationDao.unlink(milestoneId, taskId) > 0;
    }

    public List<Task> getTasksOf(long milestoneId) {
        return relationDao.findTasksOfMilestone(milestoneId);
    }

    /**
     * 删除里程碑（物理删除记录与关联，先清关联再删里程碑，保证 FK 一致）。
     */
    public boolean delete(long id) {
        getById(id);
        return db.inTransaction(conn -> {
            relationDao.replaceTasksOn(conn, id, null); // 先清空关联
            return milestoneDao.deleteOn(conn, id) > 0;
        });
    }

    private void validate(Milestone m) {
        requireNonBlank(m.getMilestoneName(), "里程碑名称");
        if (m.getProjectId() <= 0) {
            throw new AppException("里程碑必须属于一个项目");
        }
    }

    private void requireProjectExists(long projectId) {
        Project p = projectDao.findById(projectId);
        if (p == null) {
            throw new AppException("项目不存在或已被删除: id=" + projectId);
        }
    }

    private void applyStatusRule(Milestone m) {
        if (m.getStatus() == MilestoneStatus.COMPLETED) {
            if (m.getCompletedAt() == null) {
                m.setCompletedAt(TS.format(LocalDateTime.now()));
            }
        } else {
            m.setCompletedAt(null);
        }
    }

    /** 里程碑统计摘要。 */
    public static class MilestoneStats {
        public Milestone milestone;
        public long effectiveTotal;
        public long effectiveDone;
        public boolean stageReady;
    }
}
