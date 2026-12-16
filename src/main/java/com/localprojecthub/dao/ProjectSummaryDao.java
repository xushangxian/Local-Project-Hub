package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.ProjectSummary;
import com.localprojecthub.model.enums.SummaryType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 项目总结 DAO（数据库设计 4.14）。 */
public class ProjectSummaryDao extends BaseDao<ProjectSummary> {

    private static final Logger log = LoggerFactory.getLogger(ProjectSummaryDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, project_id, summary_type, background, technology_stack, core_features, development_process, " +
            "problems_solutions, final_result, personal_reflection, content, is_ai_generated, created_at, updated_at";

    public ProjectSummaryDao(DatabaseManager db) {
        super(db, log);
    }

    public long insert(ProjectSummary s) {
        String now = TS.format(LocalDateTime.now());
        long id = executeInsert(
                "INSERT INTO project_summaries (project_id, summary_type, background, technology_stack, " +
                        "core_features, development_process, problems_solutions, final_result, personal_reflection, " +
                        "content, is_ai_generated, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                s.getProjectId(),
                s.getSummaryType() == null ? SummaryType.STAGE.name() : s.getSummaryType().name(),
                s.getBackground(), s.getTechnologyStack(), s.getCoreFeatures(), s.getDevelopmentProcess(),
                s.getProblemsSolutions(), s.getFinalResult(), s.getPersonalReflection(), s.getContent(),
                s.isAiGenerated() ? 1 : 0, now, now);
        s.setId(id);
        s.setCreatedAt(now);
        s.setUpdatedAt(now);
        return id;
    }

    /** 在给定连接上插入（事务内使用）。 */
    public long insertOn(Connection conn, ProjectSummary s) {
        String now = TS.format(LocalDateTime.now());
        long id = executeInsertOn(conn,
                "INSERT INTO project_summaries (project_id, summary_type, background, technology_stack, " +
                        "core_features, development_process, problems_solutions, final_result, personal_reflection, " +
                        "content, is_ai_generated, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                s.getProjectId(),
                s.getSummaryType() == null ? SummaryType.STAGE.name() : s.getSummaryType().name(),
                s.getBackground(), s.getTechnologyStack(), s.getCoreFeatures(), s.getDevelopmentProcess(),
                s.getProblemsSolutions(), s.getFinalResult(), s.getPersonalReflection(), s.getContent(),
                s.isAiGenerated() ? 1 : 0, now, now);
        s.setId(id);
        s.setCreatedAt(now);
        s.setUpdatedAt(now);
        return id;
    }

    public int update(ProjectSummary s) {
        String now = TS.format(LocalDateTime.now());
        int rows = executeUpdate(
                "UPDATE project_summaries SET summary_type=?, background=?, technology_stack=?, core_features=?, " +
                        "development_process=?, problems_solutions=?, final_result=?, personal_reflection=?, " +
                        "content=?, is_ai_generated=?, updated_at=? WHERE id=?",
                s.getSummaryType() == null ? SummaryType.STAGE.name() : s.getSummaryType().name(),
                s.getBackground(), s.getTechnologyStack(), s.getCoreFeatures(), s.getDevelopmentProcess(),
                s.getProblemsSolutions(), s.getFinalResult(), s.getPersonalReflection(), s.getContent(),
                s.isAiGenerated() ? 1 : 0, now, s.getId());
        s.setUpdatedAt(now);
        return rows;
    }

    public ProjectSummary findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM project_summaries WHERE id=?", this::mapRow, id);
    }

    public List<ProjectSummary> findByProject(long projectId) {
        return queryList("SELECT " + COLUMNS + " FROM project_summaries WHERE project_id=? " +
                "ORDER BY created_at DESC, id DESC", this::mapRow, projectId);
    }

    public List<ProjectSummary> findByProjectAndType(long projectId, SummaryType type) {
        return queryList("SELECT " + COLUMNS + " FROM project_summaries WHERE project_id=? AND summary_type=? " +
                "ORDER BY created_at DESC, id DESC", this::mapRow, projectId, type.name());
    }

    /** 全部未删除项目的最近总结（时间线/首页用）。 */
    public List<ProjectSummary> findRecent(int limit) {
        return queryList("SELECT " + COLUMNS + " FROM project_summaries s " +
                "WHERE EXISTS (SELECT 1 FROM projects p WHERE p.id=s.project_id AND p.is_deleted=0) " +
                "ORDER BY s.created_at DESC, s.id DESC LIMIT ?", this::mapRow, limit);
    }

    public int delete(long id) {
        return executeUpdate("DELETE FROM project_summaries WHERE id=?", id);
    }

    private ProjectSummary mapRow(ResultSet rs) throws SQLException {
        ProjectSummary s = new ProjectSummary();
        s.setId(rs.getLong("id"));
        s.setProjectId(rs.getLong("project_id"));
        s.setSummaryType(SummaryType.from(rs.getString("summary_type")));
        s.setBackground(rs.getString("background"));
        s.setTechnologyStack(rs.getString("technology_stack"));
        s.setCoreFeatures(rs.getString("core_features"));
        s.setDevelopmentProcess(rs.getString("development_process"));
        s.setProblemsSolutions(rs.getString("problems_solutions"));
        s.setFinalResult(rs.getString("final_result"));
        s.setPersonalReflection(rs.getString("personal_reflection"));
        s.setContent(rs.getString("content"));
        s.setAiGenerated(rs.getInt("is_ai_generated") == 1);
        s.setCreatedAt(rs.getString("created_at"));
        s.setUpdatedAt(rs.getString("updated_at"));
        return s;
    }
}
