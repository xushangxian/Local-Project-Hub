package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.enums.LogType;
import com.localprojecthub.model.enums.SourceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 日志-任务关联 DAO（数据库设计文档 4.9）。
 *
 * <p>同一日志与同一任务不得重复关联（UNIQUE）；替换关联走事务（先清后建）。</p>
 */
public class LogTaskRelationDao extends BaseDao<Object> {

    private static final Logger log = LoggerFactory.getLogger(LogTaskRelationDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    public LogTaskRelationDao(DatabaseManager db) {
        super(db, log);
    }

    public boolean link(long logId, long taskId) {
        return executeUpdate("INSERT OR IGNORE INTO log_tasks (log_id, task_id) VALUES (?, ?)",
                logId, taskId) > 0;
    }

    /** 事务内替换某日志的全部任务关联。 */
    public void replaceTasksOn(Connection conn, long logId, List<Long> taskIds) {
        executeUpdateOn(conn, "DELETE FROM log_tasks WHERE log_id=?", logId);
        if (taskIds != null) {
            for (Long taskId : taskIds) {
                executeUpdateOn(conn, "INSERT OR IGNORE INTO log_tasks (log_id, task_id) VALUES (?, ?)",
                        logId, taskId);
            }
        }
    }

    /** 某日志关联的任务 id 列表。 */
    public List<Long> findTaskIdsOfLog(long logId) {
        return queryList("SELECT task_id FROM log_tasks WHERE log_id=? ORDER BY task_id",
                rs -> rs.getLong("task_id"), logId);
    }

    /** 与某任务关联的日志。 */
    public List<DevelopmentLog> findLogsOfTask(long taskId) {
        return queryList("SELECT l.id, l.project_id, l.title, l.content, l.log_type, l.source_type, " +
                        "l.recorded_at, l.is_deleted, l.deleted_at, l.created_at, l.updated_at " +
                        "FROM log_tasks r JOIN development_logs l ON r.log_id = l.id " +
                        "WHERE r.task_id=? AND l.is_deleted=0 ORDER BY l.recorded_at DESC",
                this::mapLog, taskId);
    }

    public int deleteByLog(long logId) {
        return executeUpdate("DELETE FROM log_tasks WHERE log_id=?", logId);
    }

    private DevelopmentLog mapLog(java.sql.ResultSet rs) throws java.sql.SQLException {
        DevelopmentLog l = new DevelopmentLog();
        l.setId(rs.getLong("id"));
        l.setProjectId(rs.getLong("project_id"));
        l.setTitle(rs.getString("title"));
        l.setContent(rs.getString("content"));
        l.setLogType(LogType.from(rs.getString("log_type")));
        l.setSourceType(SourceType.from(rs.getString("source_type")));
        l.setRecordedAt(rs.getString("recorded_at"));
        l.setDeleted(rs.getInt("is_deleted") == 1);
        l.setDeletedAt(rs.getString("deleted_at"));
        l.setCreatedAt(rs.getString("created_at"));
        l.setUpdatedAt(rs.getString("updated_at"));
        return l;
    }
}
