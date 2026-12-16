package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.TechnicalDecision;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 技术决策 DAO（数据库设计文档 4.12）。 */
public class TechnicalDecisionDao extends BaseDao<TechnicalDecision> {

    private static final Logger log = LoggerFactory.getLogger(TechnicalDecisionDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, project_id, title, background, problem_description, candidate_solutions, " +
            "advantages, disadvantages, final_decision, decision_reason, related_ai_id, created_at, updated_at";

    public TechnicalDecisionDao(DatabaseManager db) {
        super(db, log);
    }

    public long insert(TechnicalDecision d) {
        String now = TS.format(LocalDateTime.now());
        long id = executeInsert(
                "INSERT INTO technical_decisions (project_id, title, background, problem_description, " +
                        "candidate_solutions, advantages, disadvantages, final_decision, decision_reason, " +
                        "related_ai_id, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                d.getProjectId(), d.getTitle(), d.getBackground(), d.getProblemDescription(),
                d.getCandidateSolutions(), d.getAdvantages(), d.getDisadvantages(),
                d.getFinalDecision(), d.getDecisionReason(), d.getRelatedAiId(), now, now);
        d.setId(id);
        d.setCreatedAt(now);
        d.setUpdatedAt(now);
        return id;
    }

    public int update(TechnicalDecision d) {
        String now = TS.format(LocalDateTime.now());
        int rows = executeUpdate(
                "UPDATE technical_decisions SET title=?, background=?, problem_description=?, " +
                        "candidate_solutions=?, advantages=?, disadvantages=?, final_decision=?, " +
                        "decision_reason=?, related_ai_id=?, updated_at=? WHERE id=?",
                d.getTitle(), d.getBackground(), d.getProblemDescription(), d.getCandidateSolutions(),
                d.getAdvantages(), d.getDisadvantages(), d.getFinalDecision(), d.getDecisionReason(),
                d.getRelatedAiId(), now, d.getId());
        d.setUpdatedAt(now);
        return rows;
    }

    public TechnicalDecision findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM technical_decisions WHERE id=?", this::mapRow, id);
    }

    public List<TechnicalDecision> findByProject(long projectId) {
        return queryList("SELECT " + COLUMNS + " FROM technical_decisions WHERE project_id=? " +
                "ORDER BY created_at DESC, id DESC", this::mapRow, projectId);
    }

    public int delete(long id) {
        return executeUpdate("DELETE FROM technical_decisions WHERE id=?", id);
    }

    private TechnicalDecision mapRow(ResultSet rs) throws SQLException {
        TechnicalDecision d = new TechnicalDecision();
        d.setId(rs.getLong("id"));
        d.setProjectId(rs.getLong("project_id"));
        d.setTitle(rs.getString("title"));
        d.setBackground(rs.getString("background"));
        d.setProblemDescription(rs.getString("problem_description"));
        d.setCandidateSolutions(rs.getString("candidate_solutions"));
        d.setAdvantages(rs.getString("advantages"));
        d.setDisadvantages(rs.getString("disadvantages"));
        d.setFinalDecision(rs.getString("final_decision"));
        d.setDecisionReason(rs.getString("decision_reason"));
        long aiId = rs.getLong("related_ai_id");
        d.setRelatedAiId(rs.wasNull() ? null : aiId);
        d.setCreatedAt(rs.getString("created_at"));
        d.setUpdatedAt(rs.getString("updated_at"));
        return d;
    }
}
