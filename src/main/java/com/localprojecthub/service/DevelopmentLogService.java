package com.localprojecthub.service;

import com.localprojecthub.dao.DevelopmentLogDao;
import com.localprojecthub.dao.DevelopmentLogVersionDao;
import com.localprojecthub.dao.LogTaskRelationDao;
import com.localprojecthub.dao.ProjectDao;
import com.localprojecthub.dao.TaskDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AppException;
import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.DevelopmentLogVersion;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.Task;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 开发日志业务服务（数据库设计文档 4.8/4.9/4.19，SRS FR-LOG-001~005）。
 *
 * <p>关键规则：</p>
 * <ul>
 *   <li>日志必须属于存在的未删除项目，标题与内容非空；</li>
 *   <li>每次「正式修改」前把旧版本写入 development_log_versions，version_no 递增，
 *       与正文更新在同一事务内完成（2.7、DB-20、FR-LOG-005）；</li>
 *   <li>逻辑删除与恢复都不清除历史版本；</li>
 *   <li>日志-任务多对多关联去重，替换走事务；关联任务须同项目存在。</li>
 * </ul>
 */
public class DevelopmentLogService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(DevelopmentLogService.class);

    private final DevelopmentLogDao logDao;
    private final DevelopmentLogVersionDao versionDao;
    private final LogTaskRelationDao relationDao;
    private final ProjectDao projectDao;
    private final TaskDao taskDao;

    public DevelopmentLogService(DatabaseManager db) {
        super(db);
        this.logDao = new DevelopmentLogDao(db);
        this.versionDao = new DevelopmentLogVersionDao(db);
        this.relationDao = new LogTaskRelationDao(db);
        this.projectDao = new ProjectDao(db);
        this.taskDao = new TaskDao(db);
    }

    public long create(DevelopmentLog l) {
        validate(l);
        requireProjectExists(l.getProjectId());
        if (l.getRecordedAt() == null || l.getRecordedAt().isBlank()) {
            l.setRecordedAt(DevelopmentLogDao.now());
        }
        final List<Long> taskIds = l.getPendingTaskIds();
        validateTaskIds(l.getProjectId(), taskIds);
        return db.inTransaction(conn -> {
            long id = logDao.insertOn(conn, l);
            relationDao.replaceTasksOn(conn, id, taskIds);
            return id;
        });
    }

    /**
     * 正式修改日志：先把旧版本存档，再写新正文，同一事务保证原子性。
     * 历史版本不清空，删除/恢复也不影响。
     */
    public boolean update(DevelopmentLog updated) {
        validate(updated);
        DevelopmentLog old = logDao.findById(updated.getId());
        if (old == null) {
            return false;
        }
        validateTaskIds(old.getProjectId(), updated.getPendingTaskIds());
        return db.inTransaction(conn -> {
            int nextVersion = versionDao.maxVersionOn(conn, old.getId()) + 1;
            versionDao.insertOn(conn, toVersion(old, nextVersion));
            logDao.updateOn(conn, updated);
            if (updated.getPendingTaskIds() != null) {
                relationDao.replaceTasksOn(conn, updated.getId(), updated.getPendingTaskIds());
            }
            return true;
        });
    }

    public DevelopmentLog getById(long id) {
        DevelopmentLog l = logDao.findById(id);
        if (l == null) {
            throw new AppException("开发日志不存在或已被删除: id=" + id);
        }
        return l;
    }

    public List<DevelopmentLog> listByProject(long projectId) {
        return logDao.findByProject(projectId);
    }

    /** 逻辑删除（不清除历史版本）。 */
    public boolean delete(long id) {
        return logDao.softDelete(id) > 0;
    }

    /** 恢复（不清除历史版本）。 */
    public boolean restore(long id) {
        return logDao.restore(id) > 0;
    }

    /** 某日志的历史版本（version_no 升序）。 */
    public List<DevelopmentLogVersion> versionsOf(long logId) {
        return versionDao.findByLog(logId);
    }

    /** 某日志关联的任务 id。 */
    public List<Long> taskIdsOf(long logId) {
        return relationDao.findTaskIdsOfLog(logId);
    }

    /** 替换日志关联的任务（事务，校验同项目）。 */
    public void setTasks(long logId, List<Long> taskIds) {
        DevelopmentLog l = getById(logId);
        db.inTransaction(conn -> {
            validateTaskIds(l.getProjectId(), taskIds);
            relationDao.replaceTasksOn(conn, logId, taskIds);
            return null;
        });
    }

    private void validate(DevelopmentLog l) {
        requireNonBlank(l.getTitle(), "日志标题");
        requireNonBlank(l.getContent(), "日志内容");
        if (l.getProjectId() <= 0) {
            throw new AppException("日志必须属于一个项目");
        }
    }

    private void requireProjectExists(long projectId) {
        Project p = projectDao.findById(projectId);
        if (p == null) {
            throw new AppException("项目不存在或已被删除: id=" + projectId);
        }
    }

    private void validateTaskIds(long projectId, List<Long> taskIds) {
        if (taskIds == null) {
            return;
        }
        for (Long taskId : taskIds) {
            Task t = taskDao.findById(taskId);
            if (t == null) {
                throw new AppException("关联任务不存在或已删除: id=" + taskId);
            }
            if (t.getProjectId() != projectId) {
                throw new AppException("关联任务与日志不属于同一项目: taskId=" + taskId);
            }
        }
    }

    private DevelopmentLogVersion toVersion(DevelopmentLog l, int versionNo) {
        DevelopmentLogVersion v = new DevelopmentLogVersion();
        v.setLogId(l.getId());
        v.setTitle(l.getTitle());
        v.setContent(l.getContent());
        v.setLogType(l.getLogType());
        v.setSourceType(l.getSourceType());
        v.setRecordedAt(l.getRecordedAt());
        v.setVersionNo(versionNo);
        return v;
    }
}
