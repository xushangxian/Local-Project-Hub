package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.AISuggestion;
import com.localprojecthub.model.enums.SuggestionStatus;
import com.localprojecthub.model.enums.SuggestionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * AI 建议 DAO（数据库设计文档 4.11）。
 *
 * <p>阶段五仅提供待处理计数供首页/通知使用；阶段六补齐完整 CRUD、三态流转与正式任务关联。
 * 保留阶段五的统计方法以维持首页与通知逻辑不变。</p>
 */
public class AiSuggestionDao extends BaseDao<AISuggestion> {

    private static final Logger log = LoggerFactory.getLogger(AiSuggestionDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, project_id, suggestion_type, title, content, related_task_id, status, created_at, processed_at";

    public AiSuggestionDao(DatabaseManager db) {
        super(db, log);
    }

    public long insert(AISuggestion s) {
        String now = TS.format(LocalDateTime.now());
        long id = executeInsert(
                "INSERT INTO ai_suggestions (project_id, suggestion_type, title, content, related_task_id, " +
                        "status, created_at, processed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                s.getProjectId(),
                s.getSuggestionType() == null ? SuggestionType.OTHER.name() : s.getSuggestionType().name(),
                s.getTitle(), s.getContent(), s.getRelatedTaskId(),
                s.getStatus() == null ? SuggestionStatus.PENDING.name() : s.getStatus().name(),
                now, null);
        s.setId(id);
        s.setCreatedAt(now);
        return id;
    }

    public int update(AISuggestion s) {
        return executeUpdate(
                "UPDATE ai_suggestions SET title=?, content=?, suggestion_type=?, status=?, related_task_id=?, " +
                        "processed_at=? WHERE id=?",
                s.getTitle(), s.getContent(),
                s.getSuggestionType() == null ? SuggestionType.OTHER.name() : s.getSuggestionType().name(),
                s.getStatus() == null ? SuggestionStatus.PENDING.name() : s.getStatus().name(),
                s.getRelatedTaskId(), s.getProcessedAt(), s.getId());
    }

    /** 三态流转：更新状态并记录处理时间。 */
    public int updateStatus(long id, SuggestionStatus status) {
        String processedAt = status == SuggestionStatus.PENDING ? null : TS.format(LocalDateTime.now());
        return executeUpdate("UPDATE ai_suggestions SET status=?, processed_at=? WHERE id=?",
                status.name(), processedAt, id);
    }

    /** 建立建议与正式任务的关联（用户确认转为正式任务后回填，FR-AI-006）。 */
    public int linkTask(long id, long taskId) {
        return executeUpdate("UPDATE ai_suggestions SET related_task_id=?, status=?, processed_at=? WHERE id=?",
                taskId, SuggestionStatus.ACCEPTED.name(), TS.format(LocalDateTime.now()), id);
    }

    public AISuggestion findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM ai_suggestions WHERE id=?", this::mapRow, id);
    }

    public List<AISuggestion> findByProject(long projectId) {
        return queryList("SELECT " + COLUMNS + " FROM ai_suggestions WHERE project_id=? " +
                "ORDER BY created_at DESC, id DESC", this::mapRow, projectId);
    }

    public List<AISuggestion> findByProjectAndStatus(long projectId, SuggestionStatus status) {
        return queryList("SELECT " + COLUMNS + " FROM ai_suggestions WHERE project_id=? AND status=? " +
                "ORDER BY created_at DESC, id DESC", this::mapRow, projectId, status.name());
    }

    public List<AISuggestion> findByStatus(SuggestionStatus status) {
        return queryList("SELECT " + COLUMNS + " FROM ai_suggestions WHERE status=? " +
                "ORDER BY created_at DESC, id DESC", this::mapRow, status.name());
    }

    public int delete(long id) {
        return executeUpdate("DELETE FROM ai_suggestions WHERE id=?", id);
    }

    // ===== 阶段五保留的统计方法（首页/通知依赖，签名不变） =====

    /** 待处理（PENDING）建议总数（仅未删除项目）。 */
    public long countPending() {
        return count("SELECT COUNT(*) FROM ai_suggestions s " +
                "WHERE s.status='PENDING' AND EXISTS (SELECT 1 FROM projects p " +
                "WHERE p.id=s.project_id AND p.is_deleted=0)");
    }

    /** 各未删除、非暂停项目的待处理建议数列表：projectId -> count。 */
    public List<long[]> countPendingByProject() {
        List<long[]> rows = new ArrayList<>();
        String sql = "SELECT s.project_id, COUNT(*) AS c FROM ai_suggestions s " +
                "JOIN projects p ON p.id=s.project_id " +
                "WHERE s.status='PENDING' AND p.is_deleted=0 AND p.status<>'PAUSED' " +
                "GROUP BY s.project_id";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(new long[]{rs.getLong("project_id"), rs.getLong("c")});
            }
        } catch (SQLException e) {
            throw new com.localprojecthub.exception.DatabaseException("统计待处理 AI 建议失败", e);
        }
        return rows;
    }

    private long count(String sql) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new com.localprojecthub.exception.DatabaseException("统计待处理 AI 建议失败", e);
        }
    }

    private AISuggestion mapRow(ResultSet rs) throws SQLException {
        AISuggestion s = new AISuggestion();
        s.setId(rs.getLong("id"));
        s.setProjectId(rs.getLong("project_id"));
        s.setSuggestionType(SuggestionType.from(rs.getString("suggestion_type")));
        s.setTitle(rs.getString("title"));
        s.setContent(rs.getString("content"));
        long taskId = rs.getLong("related_task_id");
        s.setRelatedTaskId(rs.wasNull() ? null : taskId);
        s.setStatus(SuggestionStatus.from(rs.getString("status")));
        s.setCreatedAt(rs.getString("created_at"));
        s.setProcessedAt(rs.getString("processed_at"));
        return s;
    }
}
