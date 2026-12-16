package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;
import com.localprojecthub.model.DevelopmentLog;
import com.localprojecthub.model.enums.LogType;
import com.localprojecthub.model.enums.SourceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 开发日志 DAO（数据库设计文档 4.8）。默认查询排除逻辑删除记录。
 */
public class DevelopmentLogDao extends BaseDao<DevelopmentLog> {

    private static final Logger log = LoggerFactory.getLogger(DevelopmentLogDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, project_id, title, content, log_type, source_type, recorded_at, " +
            "is_deleted, deleted_at, created_at, updated_at";

    public DevelopmentLogDao(DatabaseManager db) {
        super(db, log);
    }

    /** 生成当前时间戳（供 Service 编排 recorded_at 使用）。 */
    public static String now() {
        return TS.format(LocalDateTime.now());
    }

    public long insert(DevelopmentLog l) {
        String now = TS.format(LocalDateTime.now());
        String sql = "INSERT INTO development_logs (project_id, title, content, log_type, source_type, " +
                "recorded_at, is_deleted, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)";
        long id = executeInsert(sql,
                l.getProjectId(), l.getTitle(), l.getContent(),
                l.getLogType().name(), l.getSourceType().name(),
                l.getRecordedAt(), now, now);
        l.setId(id);
        l.setCreatedAt(now);
        l.setUpdatedAt(now);
        return id;
    }

    /** 事务内插入（供"保存历史版本 + 更新正文"原子编排）。 */
    public long insertOn(Connection conn, DevelopmentLog l) {
        String now = TS.format(LocalDateTime.now());
        long id = executeInsertOn(conn,
                "INSERT INTO development_logs (project_id, title, content, log_type, source_type, " +
                        "recorded_at, is_deleted, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)",
                l.getProjectId(), l.getTitle(), l.getContent(),
                l.getLogType().name(), l.getSourceType().name(),
                l.getRecordedAt(), now, now);
        l.setId(id);
        l.setCreatedAt(now);
        l.setUpdatedAt(now);
        return id;
    }

    /** 更新日志正文（不含逻辑删除字段）。 */
    public int update(DevelopmentLog l) {
        String now = TS.format(LocalDateTime.now());
        int rows = executeUpdate(
                "UPDATE development_logs SET title=?, content=?, log_type=?, source_type=?, " +
                        "recorded_at=?, updated_at=? WHERE id=? AND is_deleted=0",
                l.getTitle(), l.getContent(), l.getLogType().name(), l.getSourceType().name(),
                l.getRecordedAt(), now, l.getId());
        l.setUpdatedAt(now);
        return rows;
    }

    /** 事务内更新正文。 */
    public int updateOn(Connection conn, DevelopmentLog l) {
        String now = TS.format(LocalDateTime.now());
        int rows = executeUpdateOn(conn,
                "UPDATE development_logs SET title=?, content=?, log_type=?, source_type=?, " +
                        "recorded_at=?, updated_at=? WHERE id=? AND is_deleted=0",
                l.getTitle(), l.getContent(), l.getLogType().name(), l.getSourceType().name(),
                l.getRecordedAt(), now, l.getId());
        l.setUpdatedAt(now);
        return rows;
    }

    public DevelopmentLog findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM development_logs WHERE id=? AND is_deleted=0", this::mapRow, id);
    }

    public DevelopmentLog findByIdIncludingDeleted(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM development_logs WHERE id=?", this::mapRow, id);
    }

    public List<DevelopmentLog> findByProject(long projectId) {
        return queryList("SELECT " + COLUMNS + " FROM development_logs WHERE project_id=? AND is_deleted=0 " +
                "ORDER BY recorded_at DESC, id DESC", this::mapRow, projectId);
    }

    public List<DevelopmentLog> findByProjectAndType(long projectId, LogType type) {
        return queryList("SELECT " + COLUMNS + " FROM development_logs " +
                "WHERE project_id=? AND is_deleted=0 AND log_type=? ORDER BY recorded_at DESC, id DESC",
                this::mapRow, projectId, type.name());
    }

    /** 全部未删除项目的最近日志（首页最近开发记录用）。 */
    public List<DevelopmentLog> findRecent(int limit) {
        return queryList("SELECT " + COLUMNS + " FROM development_logs l " +
                "WHERE l.is_deleted=0 AND EXISTS (SELECT 1 FROM projects p WHERE p.id=l.project_id AND p.is_deleted=0) " +
                "ORDER BY l.recorded_at DESC, l.id DESC LIMIT ?", this::mapRow, limit);
    }

    /** 某项目最新一条未删除日志的 recorded_at（长期未更新判断用），无则返回 null。 */
    public String latestRecordedAt(long projectId) {
        return queryOne("SELECT MAX(recorded_at) AS t FROM development_logs " +
                "WHERE project_id=? AND is_deleted=0", rs -> rs.getString("t"), projectId);
    }

    /** 逻辑删除（不改历史版本）。 */
    public int softDelete(long id) {
        String now = TS.format(LocalDateTime.now());
        return executeUpdate("UPDATE development_logs SET is_deleted=1, deleted_at=?, updated_at=? " +
                "WHERE id=? AND is_deleted=0", now, now, id);
    }

    /** 恢复（不改历史版本）。 */
    public int restore(long id) {
        String now = TS.format(LocalDateTime.now());
        return executeUpdate("UPDATE development_logs SET is_deleted=0, deleted_at=NULL, updated_at=? " +
                "WHERE id=? AND is_deleted=1", now, id);
    }

    private DevelopmentLog mapRow(ResultSet rs) throws SQLException {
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
