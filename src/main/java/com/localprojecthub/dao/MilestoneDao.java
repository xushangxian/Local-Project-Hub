package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;
import com.localprojecthub.model.Milestone;
import com.localprojecthub.model.enums.MilestoneStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 里程碑数据访问对象（数据库设计文档 4.7）。 */
public class MilestoneDao extends BaseDao<Milestone> {

    private static final Logger log = LoggerFactory.getLogger(MilestoneDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, project_id, milestone_name, description, planned_date, completed_at, " +
            "status, sort_order, created_at, updated_at";

    public MilestoneDao(DatabaseManager db) {
        super(db, log);
    }

    public long insert(Milestone m) {
        String now = TS.format(LocalDateTime.now());
        String sql = "INSERT INTO milestones (project_id, milestone_name, description, planned_date, " +
                "completed_at, status, sort_order, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        long id = executeInsert(sql,
                m.getProjectId(), m.getMilestoneName(), m.getDescription(), m.getPlannedDate(),
                m.getCompletedAt(), m.getStatus().name(), m.getSortOrder(), now, now);
        m.setId(id);
        m.setCreatedAt(now);
        m.setUpdatedAt(now);
        return id;
    }

    public int update(Milestone m) {
        String now = TS.format(LocalDateTime.now());
        int rows = executeUpdate(
                "UPDATE milestones SET milestone_name=?, description=?, planned_date=?, completed_at=?, " +
                        "status=?, sort_order=?, updated_at=? WHERE id=?",
                m.getMilestoneName(), m.getDescription(), m.getPlannedDate(), m.getCompletedAt(),
                m.getStatus().name(), m.getSortOrder(), now, m.getId());
        m.setUpdatedAt(now);
        return rows;
    }

    public int updateOn(Connection conn, Milestone m) {
        String now = TS.format(LocalDateTime.now());
        int rows = executeUpdateOn(conn,
                "UPDATE milestones SET milestone_name=?, description=?, planned_date=?, completed_at=?, " +
                        "status=?, sort_order=?, updated_at=? WHERE id=?",
                m.getMilestoneName(), m.getDescription(), m.getPlannedDate(), m.getCompletedAt(),
                m.getStatus().name(), m.getSortOrder(), now, m.getId());
        m.setUpdatedAt(now);
        return rows;
    }

    public Milestone findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM milestones WHERE id=?", this::mapRow, id);
    }

    public Milestone findByIdOn(Connection conn, long id) {
        return queryOneOn(conn, "SELECT " + COLUMNS + " FROM milestones WHERE id=?", this::mapRow, id);
    }

    public List<Milestone> findByProject(long projectId) {
        return queryList("SELECT " + COLUMNS + " FROM milestones WHERE project_id=? " +
                "ORDER BY sort_order, id", this::mapRow, projectId);
    }

    public int delete(long id) {
        return executeUpdate("DELETE FROM milestones WHERE id=?", id);
    }

    /** 事务内删除里程碑，复用传入连接。 */
    public int deleteOn(Connection conn, long id) {
        return executeUpdateOn(conn, "DELETE FROM milestones WHERE id=?", id);
    }

    /** 里程碑关联的有效任务数（排除已删除与已取消，设计文档 2.6 / 4.18）。 */
    public long countEffectiveTasks(long milestoneId) {
        String sql = "SELECT COUNT(*) FROM task_milestone_relations r " +
                "JOIN tasks t ON r.task_id = t.id " +
                "WHERE r.milestone_id=? AND t.is_deleted=0 AND t.status<>'CANCELLED'";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, milestoneId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new DatabaseException("统计里程碑有效任务失败", e);
        }
    }

    /** 里程碑关联的有效任务中已完成的数量。 */
    public long countEffectiveDoneTasks(long milestoneId) {
        String sql = "SELECT COUNT(*) FROM task_milestone_relations r " +
                "JOIN tasks t ON r.task_id = t.id " +
                "WHERE r.milestone_id=? AND t.is_deleted=0 AND t.status<>'CANCELLED' AND t.status='COMPLETED'";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, milestoneId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new DatabaseException("统计里程碑已完成任务失败", e);
        }
    }

    private Milestone mapRow(ResultSet rs) throws SQLException {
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
