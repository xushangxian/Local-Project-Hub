package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.ProjectSummaryVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 项目总结历史版本 DAO（数据库设计 4.14）。正式保存/更新总结时追加版本，不可变。 */
public class ProjectSummaryVersionDao extends BaseDao<ProjectSummaryVersion> {

    private static final Logger log = LoggerFactory.getLogger(ProjectSummaryVersionDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, summary_id, project_id, version_no, content, is_ai_generated, created_at";

    public ProjectSummaryVersionDao(DatabaseManager db) {
        super(db, log);
    }

    /** 在给定连接上追加版本（事务内使用），返回版本号。 */
    public int insertOn(Connection conn, long summaryId, long projectId, int versionNo,
                        String content, boolean aiGenerated) {
        executeInsertOn(conn,
                "INSERT INTO project_summary_versions (summary_id, project_id, version_no, content, " +
                        "is_ai_generated, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                summaryId, projectId, versionNo, content, aiGenerated ? 1 : 0,
                TS.format(LocalDateTime.now()));
        return versionNo;
    }

    public int maxVersionOn(Connection conn, long summaryId) {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COALESCE(MAX(version_no), 0) FROM project_summary_versions WHERE summary_id=?")) {
            ps.setLong(1, summaryId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw new com.localprojecthub.exception.DatabaseException("查询总结最大版本失败", e);
        }
    }

    public List<ProjectSummaryVersion> findBySummary(long summaryId) {
        return queryList("SELECT " + COLUMNS + " FROM project_summary_versions WHERE summary_id=? " +
                "ORDER BY version_no DESC", this::mapRow, summaryId);
    }

    private ProjectSummaryVersion mapRow(ResultSet rs) throws SQLException {
        ProjectSummaryVersion v = new ProjectSummaryVersion();
        v.setId(rs.getLong("id"));
        v.setSummaryId(rs.getLong("summary_id"));
        v.setProjectId(rs.getLong("project_id"));
        v.setVersionNo(rs.getInt("version_no"));
        v.setContent(rs.getString("content"));
        v.setAiGenerated(rs.getInt("is_ai_generated") == 1);
        v.setCreatedAt(rs.getString("created_at"));
        return v;
    }
}
