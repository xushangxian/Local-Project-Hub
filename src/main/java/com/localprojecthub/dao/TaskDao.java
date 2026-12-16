package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.Priority;
import com.localprojecthub.model.enums.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 任务数据访问对象（数据库设计文档 4.6）。
 *
 * <p>默认查询排除逻辑删除记录。任务的增删改会由 schema.sql 中的触发器
 * 自动重算 projects.auto_progress，因此 DAO 不手动维护进度。</p>
 */
public class TaskDao extends BaseDao<Task> {

    private static final Logger log = LoggerFactory.getLogger(TaskDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, project_id, title, description, status, priority, due_date, completed_at, " +
            "sort_order, created_at, updated_at, is_deleted, deleted_at";

    public TaskDao(DatabaseManager db) {
        super(db, log);
    }

    public long insert(Task t) {
        String now = TS.format(LocalDateTime.now());
        String sql = "INSERT INTO tasks (project_id, title, description, status, priority, due_date, " +
                "completed_at, sort_order, created_at, updated_at, is_deleted) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)";
        long id = executeInsert(sql,
                t.getProjectId(), t.getTitle(), t.getDescription(),
                t.getStatus().name(), t.getPriority().name(), t.getDueDate(),
                t.getCompletedAt(), t.getSortOrder(), now, now);
        t.setId(id);
        t.setCreatedAt(now);
        t.setUpdatedAt(now);
        return id;
    }

    /** 在给定连接上插入任务（事务内使用，如 AI 建议转正式任务）。 */
    public long insertOn(Connection conn, Task t) {
        String now = TS.format(LocalDateTime.now());
        String sql = "INSERT INTO tasks (project_id, title, description, status, priority, due_date, " +
                "completed_at, sort_order, created_at, updated_at, is_deleted) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)";
        long id = executeInsertOn(conn, sql,
                t.getProjectId(), t.getTitle(), t.getDescription(),
                t.getStatus().name(), t.getPriority().name(), t.getDueDate(),
                t.getCompletedAt(), t.getSortOrder(), now, now);
        t.setId(id);
        t.setCreatedAt(now);
        t.setUpdatedAt(now);
        return id;
    }

    public int update(Task t) {
        String now = TS.format(LocalDateTime.now());
        String sql = "UPDATE tasks SET title=?, description=?, status=?, priority=?, due_date=?, " +
                "completed_at=?, sort_order=?, updated_at=? WHERE id=? AND is_deleted=0";
        int rows = executeUpdate(sql,
                t.getTitle(), t.getDescription(), t.getStatus().name(), t.getPriority().name(),
                t.getDueDate(), t.getCompletedAt(), t.getSortOrder(), now, t.getId());
        t.setUpdatedAt(now);
        return rows;
    }

    /** 事务内更新任务（供 Service 编排多步操作）。 */
    public int updateOn(Connection conn, Task t) {
        String now = TS.format(LocalDateTime.now());
        int rows = executeUpdateOn(conn,
                "UPDATE tasks SET title=?, description=?, status=?, priority=?, due_date=?, " +
                        "completed_at=?, sort_order=?, updated_at=? WHERE id=? AND is_deleted=0",
                t.getTitle(), t.getDescription(), t.getStatus().name(), t.getPriority().name(),
                t.getDueDate(), t.getCompletedAt(), t.getSortOrder(), now, t.getId());
        t.setUpdatedAt(now);
        return rows;
    }

    public Task findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM tasks WHERE id=? AND is_deleted=0", this::mapRow, id);
    }

    public Task findByIdIncludingDeleted(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM tasks WHERE id=?", this::mapRow, id);
    }

    public List<Task> findByProject(long projectId) {
        return queryList("SELECT " + COLUMNS + " FROM tasks WHERE project_id=? AND is_deleted=0 " +
                "ORDER BY sort_order, id", this::mapRow, projectId);
    }

    public List<Task> findByProjectAndStatus(long projectId, TaskStatus status) {
        return queryList("SELECT " + COLUMNS + " FROM tasks WHERE project_id=? AND is_deleted=0 AND status=? " +
                "ORDER BY sort_order, id", this::mapRow, projectId, status.name());
    }

    /** 逻辑删除（触发器自动重算进度）。 */
    public int softDelete(long id) {
        String now = TS.format(LocalDateTime.now());
        return executeUpdate("UPDATE tasks SET is_deleted=1, deleted_at=?, updated_at=? " +
                "WHERE id=? AND is_deleted=0", now, now, id);
    }

    /** 恢复任务；状态保持不变，触发器按当前状态重新纳入进度（已取消除外）。 */
    public int restore(long id) {
        String now = TS.format(LocalDateTime.now());
        return executeUpdate("UPDATE tasks SET is_deleted=0, deleted_at=NULL, updated_at=? " +
                "WHERE id=? AND is_deleted=1", now, id);
    }

    /** 全项目待完成任务（TODO / IN_PROGRESS，未删除），按截止日期升序、空值靠后。用于首页待办。 */
    public List<Task> findPendingAll(int limit) {
        return queryList("SELECT " + COLUMNS + " FROM tasks " +
                "WHERE is_deleted=0 AND status IN ('TODO','IN_PROGRESS') " +
                "ORDER BY CASE WHEN due_date IS NULL THEN 1 ELSE 0 END, due_date, priority DESC, id LIMIT ?",
                this::mapRow, limit);
    }

    /** 近期截止的任务（截止日期在 [fromIso, toIso] 内，未完成/未取消/未删除，且所属项目活跃）。 */
    public List<Task> findUpcomingDue(String fromIso, String toIso) {
        return queryList("SELECT " + COLUMNS + " FROM tasks t " +
                "WHERE t.is_deleted=0 AND t.status NOT IN ('COMPLETED','CANCELLED') " +
                "AND t.due_date IS NOT NULL AND t.due_date>=? AND t.due_date<=? " +
                "AND EXISTS (SELECT 1 FROM projects p WHERE p.id=t.project_id AND p.is_deleted=0 " +
                "AND p.status NOT IN ('PAUSED','COMPLETED')) " +
                "ORDER BY t.due_date", this::mapRow, fromIso, toIso);
    }

    /** 逾期任务（截止日期早于 todayIso，未完成/未取消/未删除，且所属项目活跃）。 */
    public List<Task> findOverdue(String todayIso) {
        return queryList("SELECT " + COLUMNS + " FROM tasks t " +
                "WHERE t.is_deleted=0 AND t.status NOT IN ('COMPLETED','CANCELLED') " +
                "AND t.due_date IS NOT NULL AND t.due_date<? " +
                "AND EXISTS (SELECT 1 FROM projects p WHERE p.id=t.project_id AND p.is_deleted=0 " +
                "AND p.status NOT IN ('PAUSED','COMPLETED')) " +
                "ORDER BY t.due_date", this::mapRow, todayIso);
    }

    /** 某项目最近一次任务完成时间（长期未更新判断用），无则返回 null。 */
    public String latestCompletedAt(long projectId) {
        return queryOne("SELECT MAX(completed_at) AS t FROM tasks " +
                "WHERE project_id=? AND is_deleted=0 AND completed_at IS NOT NULL",
                rs -> rs.getString("t"), projectId);
    }

    /** 有效任务数（未删除、未取消）——里程碑统计用。 */
    public long countEffectiveByProject(long projectId) {
        return count("SELECT COUNT(*) FROM tasks WHERE project_id=? AND is_deleted=0 AND status<>'CANCELLED'",
                projectId);
    }

    /** 有效且已完成的任务数。 */
    public long countEffectiveDoneByProject(long projectId) {
        return count("SELECT COUNT(*) FROM tasks WHERE project_id=? AND is_deleted=0 " +
                "AND status<>'CANCELLED' AND status='COMPLETED'", projectId);
    }

    private long count(String sql, long projectId) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new DatabaseException("统计任务数量失败", e);
        }
    }

    private Task mapRow(ResultSet rs) throws SQLException {
        Task t = new Task();
        t.setId(rs.getLong("id"));
        t.setProjectId(rs.getLong("project_id"));
        t.setTitle(rs.getString("title"));
        t.setDescription(rs.getString("description"));
        t.setStatus(TaskStatus.from(rs.getString("status")));
        t.setPriority(Priority.from(rs.getString("priority")));
        t.setDueDate(rs.getString("due_date"));
        t.setCompletedAt(rs.getString("completed_at"));
        t.setSortOrder(rs.getInt("sort_order"));
        t.setCreatedAt(rs.getString("created_at"));
        t.setUpdatedAt(rs.getString("updated_at"));
        t.setDeleted(rs.getInt("is_deleted") == 1);
        t.setDeletedAt(rs.getString("deleted_at"));
        return t;
    }
}
