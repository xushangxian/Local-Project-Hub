package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.AICollaboration;
import com.localprojecthub.model.enums.VerificationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** AI 协作记录 DAO（数据库设计 4.10）。 */
public class AICollaborationDao extends BaseDao<AICollaboration> {

    private static final Logger log = LoggerFactory.getLogger(AICollaborationDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, project_id, task_id, tool_name, task_description, original_content, ai_output, " +
            "user_verification, verification_status, created_at, updated_at";

    public AICollaborationDao(DatabaseManager db) {
        super(db, log);
    }

    public long insert(AICollaboration c) {
        String now = TS.format(LocalDateTime.now());
        long id = executeInsert(
                "INSERT INTO ai_collaborations (project_id, task_id, tool_name, task_description, " +
                        "original_content, ai_output, user_verification, verification_status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                c.getProjectId(), c.getTaskId(), c.getToolName(), c.getTaskDescription(),
                c.getOriginalContent(), c.getAiOutput(), c.getUserVerification(),
                c.getVerificationStatus() == null ? VerificationStatus.PENDING.name() : c.getVerificationStatus().name(),
                now, now);
        c.setId(id);
        c.setCreatedAt(now);
        c.setUpdatedAt(now);
        return id;
    }

    public int update(AICollaboration c) {
        String now = TS.format(LocalDateTime.now());
        int rows = executeUpdate(
                "UPDATE ai_collaborations SET task_id=?, tool_name=?, task_description=?, original_content=?, " +
                        "ai_output=?, user_verification=?, verification_status=?, updated_at=? WHERE id=?",
                c.getTaskId(), c.getToolName(), c.getTaskDescription(), c.getOriginalContent(),
                c.getAiOutput(), c.getUserVerification(),
                c.getVerificationStatus() == null ? VerificationStatus.PENDING.name() : c.getVerificationStatus().name(),
                now, c.getId());
        c.setUpdatedAt(now);
        return rows;
    }

    /** 更新验证状态（FR-AI-004：只有用户验证 PASSED 才可据此推进任务）。 */
    public int updateVerification(long id, VerificationStatus status, String userVerification) {
        String now = TS.format(LocalDateTime.now());
        return executeUpdate(
                "UPDATE ai_collaborations SET verification_status=?, user_verification=?, updated_at=? WHERE id=?",
                status.name(), userVerification, now, id);
    }

    public AICollaboration findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM ai_collaborations WHERE id=?", this::mapRow, id);
    }

    public List<AICollaboration> findByProject(long projectId) {
        return queryList("SELECT " + COLUMNS + " FROM ai_collaborations WHERE project_id=? " +
                "ORDER BY created_at DESC, id DESC", this::mapRow, projectId);
    }

    /** 全部未删除项目的最近协作（首页/时间线用）。 */
    public List<AICollaboration> findRecent(int limit) {
        return queryList("SELECT " + COLUMNS + " FROM ai_collaborations c " +
                "WHERE EXISTS (SELECT 1 FROM projects p WHERE p.id=c.project_id AND p.is_deleted=0) " +
                "ORDER BY c.created_at DESC, c.id DESC LIMIT ?", this::mapRow, limit);
    }

    public int delete(long id) {
        return executeUpdate("DELETE FROM ai_collaborations WHERE id=?", id);
    }

    private AICollaboration mapRow(ResultSet rs) throws SQLException {
        AICollaboration c = new AICollaboration();
        c.setId(rs.getLong("id"));
        c.setProjectId(rs.getLong("project_id"));
        long taskId = rs.getLong("task_id");
        c.setTaskId(rs.wasNull() ? null : taskId);
        c.setToolName(rs.getString("tool_name"));
        c.setTaskDescription(rs.getString("task_description"));
        c.setOriginalContent(rs.getString("original_content"));
        c.setAiOutput(rs.getString("ai_output"));
        c.setUserVerification(rs.getString("user_verification"));
        c.setVerificationStatus(VerificationStatus.from(rs.getString("verification_status")));
        c.setCreatedAt(rs.getString("created_at"));
        c.setUpdatedAt(rs.getString("updated_at"));
        return c;
    }
}
