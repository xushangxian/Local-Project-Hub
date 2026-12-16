package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;
import com.localprojecthub.model.Milestone;
import com.localprojecthub.model.Task;
import com.localprojecthub.model.enums.MilestoneStatus;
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
 * 任务-里程碑多对多关联 DAO（数据库设计文档 4.18）。
 *
 * <p>同一任务与同一里程碑不得重复关联（UNIQUE）。删除或取消任务时不删除关联关系。
 * 关联查询时由调用方按需过滤已删除/已取消任务。</p>
 */
public class TaskMilestoneRelationDao extends BaseDao<Object> {

    private static final Logger log = LoggerFactory.getLogger(TaskMilestoneRelationDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    public TaskMilestoneRelationDao(DatabaseManager db) {
        super(db, log);
    }

    /** 建立关联；INSERT OR IGNORE 实现去重（设计文档 2.6）。 */
    public boolean link(long milestoneId, long taskId) {
        return executeUpdate("INSERT OR IGNORE INTO task_milestone_relations " +
                "(milestone_id, task_id, created_at) VALUES (?, ?, ?)",
                milestoneId, taskId, TS.format(LocalDateTime.now())) > 0;
    }

    /** 事务内建立关联。 */
    public boolean linkOn(Connection conn, long milestoneId, long taskId) {
        return executeUpdateOn(conn, "INSERT OR IGNORE INTO task_milestone_relations " +
                "(milestone_id, task_id, created_at) VALUES (?, ?, ?)",
                milestoneId, taskId, TS.format(LocalDateTime.now())) > 0;
    }

    public int unlink(long milestoneId, long taskId) {
        return executeUpdate("DELETE FROM task_milestone_relations WHERE milestone_id=? AND task_id=?",
                milestoneId, taskId);
    }

    public int unlinkOn(Connection conn, long milestoneId, long taskId) {
        return executeUpdateOn(conn, "DELETE FROM task_milestone_relations WHERE milestone_id=? AND task_id=?",
                milestoneId, taskId);
    }

    /** 替换某里程碑的全部任务关联（事务内先清后建）。 */
    public void replaceTasksOn(Connection conn, long milestoneId, List<Long> taskIds) {
        executeUpdateOn(conn, "DELETE FROM task_milestone_relations WHERE milestone_id=?", milestoneId);
        if (taskIds != null) {
            for (Long taskId : taskIds) {
                linkOn(conn, milestoneId, taskId);
            }
        }
    }

    /** 某里程碑关联的任务（默认排除已删除任务；已取消任务仍返回，由上层据状态处理）。 */
    public List<Task> findTasksOfMilestone(long milestoneId) {
        return queryList("SELECT t.id, t.project_id, t.title, t.description, t.status, t.priority, " +
                        "t.due_date, t.completed_at, t.sort_order, t.created_at, t.updated_at, " +
                        "t.is_deleted, t.deleted_at FROM task_milestone_relations r " +
                        "JOIN tasks t ON r.task_id = t.id WHERE r.milestone_id=? AND t.is_deleted=0 " +
                        "ORDER BY t.sort_order, t.id", this::mapTask, milestoneId);
    }

    /** 某任务关联的里程碑。 */
    public List<Milestone> findMilestonesOfTask(long taskId) {
        return queryList("SELECT m.id, m.project_id, m.milestone_name, m.description, m.planned_date, " +
                        "m.completed_at, m.status, m.sort_order, m.created_at, m.updated_at " +
                        "FROM task_milestone_relations r JOIN milestones m ON r.milestone_id = m.id " +
                        "WHERE r.task_id=? ORDER BY m.sort_order, m.id", this::mapMilestone, taskId);
    }

    public boolean exists(long milestoneId, long taskId) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT 1 FROM task_milestone_relations WHERE milestone_id=? AND task_id=?")) {
            ps.setLong(1, milestoneId);
            ps.setLong(2, taskId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DatabaseException("查询任务里程碑关联失败", e);
        }
    }

    private Task mapTask(ResultSet rs) throws SQLException {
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

    private Milestone mapMilestone(ResultSet rs) throws SQLException {
        Milestone m = new Milestone();
        m.setId(rs.getLong("id"));
        m.setProjectId(rs.getLong("project_id"));
        m.setMilestoneName(rs.getString("milestone_name"));
        m.setDescription(rs.getString("description"));
        m.setPlannedDate(rs.getString("planned_date"));
        m.setCompletedAt(rs.getString("completed_at"));
        m.setStatus(MilestoneStatus.from(rs.getString("status")));
        m.setSortOrder(rs.getInt("sort_order"));
        m.setCreatedAt(rs.getString("created_at"));
        m.setUpdatedAt(rs.getString("updated_at"));
        return m;
    }
}
