package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;
import com.localprojecthub.model.Project;
import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;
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
 * 项目数据访问对象（架构文档 6.2）。
 *
 * <p>默认查询均排除逻辑删除记录；findByIdIncludingDeleted 供恢复场景使用。
 * 时间字段统一用 ISO 8601（含时分秒）写入。</p>
 */
public class ProjectDao extends BaseDao<Project> {

    private static final Logger log = LoggerFactory.getLogger(ProjectDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private static final String SELECT_COLUMNS =
            "id, project_name, description, project_type_id, status, progress_mode, " +
            "auto_progress, manual_progress, start_date, expected_end_date, actual_end_date, " +
            "main_directory_id, sort_order, created_at, updated_at, is_deleted, deleted_at";

    public ProjectDao(DatabaseManager db) {
        super(db, log);
    }

    public long insert(Project p) {
        String now = TS.format(LocalDateTime.now());
        String sql = "INSERT INTO projects (project_name, description, project_type_id, status, progress_mode, " +
                "auto_progress, manual_progress, start_date, expected_end_date, actual_end_date, " +
                "main_directory_id, sort_order, created_at, updated_at, is_deleted) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)";
        long id = executeInsert(sql,
                p.getProjectName(), p.getDescription(), p.getProjectTypeId(),
                p.getStatus().name(), p.getProgressMode().name(),
                p.getAutoProgress(), p.getManualProgress(),
                p.getStartDate(), p.getExpectedEndDate(), p.getActualEndDate(),
                p.getMainDirectoryId(), p.getSortOrder(), now, now);
        p.setId(id);
        p.setCreatedAt(now);
        p.setUpdatedAt(now);
        return id;
    }

    public int update(Project p) {
        String now = TS.format(LocalDateTime.now());
        String sql = "UPDATE projects SET project_name=?, description=?, project_type_id=?, status=?, " +
                "progress_mode=?, auto_progress=?, manual_progress=?, start_date=?, expected_end_date=?, " +
                "actual_end_date=?, main_directory_id=?, sort_order=?, updated_at=? WHERE id=? AND is_deleted=0";
        int rows = executeUpdate(sql,
                p.getProjectName(), p.getDescription(), p.getProjectTypeId(), p.getStatus().name(),
                p.getProgressMode().name(), p.getAutoProgress(), p.getManualProgress(),
                p.getStartDate(), p.getExpectedEndDate(), p.getActualEndDate(),
                p.getMainDirectoryId(), p.getSortOrder(), now, p.getId());
        p.setUpdatedAt(now);
        return rows;
    }

    public Project findById(long id) {
        return queryOne("SELECT " + SELECT_COLUMNS + " FROM projects WHERE id=? AND is_deleted=0",
                this::mapRow, id);
    }

    /** 包含已删除记录，供恢复场景使用。 */
    public Project findByIdIncludingDeleted(long id) {
        return queryOne("SELECT " + SELECT_COLUMNS + " FROM projects WHERE id=?", this::mapRow, id);
    }

    /** 查询全部未删除项目，按手动排序值、更新时间排序。 */
    public List<Project> findAll() {
        return queryList("SELECT " + SELECT_COLUMNS +
                " FROM projects WHERE is_deleted=0 ORDER BY sort_order, updated_at DESC", this::mapRow);
    }

    public List<Project> findByStatus(ProjectStatus status) {
        return queryList("SELECT " + SELECT_COLUMNS +
                        " FROM projects WHERE is_deleted=0 AND status=? ORDER BY sort_order, updated_at DESC",
                this::mapRow, status.name());
    }

    /** 逻辑删除：仅置标记与时间，保留所有关联记录（设计文档 7.5）。 */
    public int softDelete(long id) {
        String now = TS.format(LocalDateTime.now());
        return executeUpdate("UPDATE projects SET is_deleted=1, deleted_at=?, updated_at=? WHERE id=? AND is_deleted=0",
                now, now, id);
    }

    /** 恢复项目：清空删除标记，但不恢复用户单独删除的子记录（设计文档 7.5）。 */
    public int restore(long id) {
        String now = TS.format(LocalDateTime.now());
        return executeUpdate("UPDATE projects SET is_deleted=0, deleted_at=NULL, updated_at=? WHERE id=? AND is_deleted=1",
                now, id);
    }

    /** 统计未删除项目数量（进度/首页统计用）。 */
    public long countAll() {
        return count("SELECT COUNT(*) FROM projects WHERE is_deleted=0");
    }

    /** 按状态统计未删除项目数量（首页统计用）。 */
    public long countByStatus(ProjectStatus status) {
        return count("SELECT COUNT(*) FROM projects WHERE is_deleted=0 AND status=?", status.name());
    }

    /** 近期更新的未删除项目（首页近期项目用）。 */
    public List<Project> findRecent(int limit) {
        return queryList("SELECT " + SELECT_COLUMNS +
                " FROM projects WHERE is_deleted=0 ORDER BY updated_at DESC, id DESC LIMIT ?", this::mapRow, limit);
    }

    /** 统计活跃项目（未删除、非暂停）中截止日期在 [now, now+days] 内的项目数。 */
    public List<Project> findDeadlineSoon(String fromIso, String toIso) {
        return queryList("SELECT " + SELECT_COLUMNS + " FROM projects " +
                "WHERE is_deleted=0 AND status<>'PAUSED' AND status<>'COMPLETED' " +
                "AND expected_end_date IS NOT NULL AND expected_end_date>=? AND expected_end_date<=? " +
                "ORDER BY expected_end_date", this::mapRow, fromIso, toIso);
    }

    /** 长期未更新的活跃项目：updated_at <= 阈值，且非暂停非完成。 */
    public List<Project> findInactive(String beforeIso) {
        return queryList("SELECT " + SELECT_COLUMNS + " FROM projects " +
                "WHERE is_deleted=0 AND status='IN_PROGRESS' AND updated_at<=? " +
                "ORDER BY updated_at", this::mapRow, beforeIso);
    }

    private long count(String sql, Object... params) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParamsForCount(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new DatabaseException("统计失败: " + sql, e);
        }
    }

    private void bindParamsForCount(PreparedStatement ps, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            if (p == null) {
                ps.setNull(i + 1, java.sql.Types.NULL);
            } else if (p instanceof Long l) {
                ps.setLong(i + 1, l);
            } else if (p instanceof Integer n) {
                ps.setInt(i + 1, n);
            } else {
                ps.setString(i + 1, p.toString());
            }
        }
    }

    /** 事务内更新项目主体，复用传入连接。 */
    public int updateOn(Connection conn, Project p) {
        String now = TS.format(LocalDateTime.now());
        String sql = "UPDATE projects SET project_name=?, description=?, project_type_id=?, status=?, " +
                "progress_mode=?, auto_progress=?, manual_progress=?, start_date=?, expected_end_date=?, " +
                "actual_end_date=?, main_directory_id=?, sort_order=?, updated_at=? WHERE id=? AND is_deleted=0";
        int rows = executeUpdateOn(conn, sql,
                p.getProjectName(), p.getDescription(), p.getProjectTypeId(), p.getStatus().name(),
                p.getProgressMode().name(), p.getAutoProgress(), p.getManualProgress(),
                p.getStartDate(), p.getExpectedEndDate(), p.getActualEndDate(),
                p.getMainDirectoryId(), p.getSortOrder(), now, p.getId());
        p.setUpdatedAt(now);
        return rows;
    }

    /** 事务内插入项目，复用传入连接。 */
    public long insertOn(Connection conn, Project p) {
        String now = TS.format(LocalDateTime.now());
        String sql = "INSERT INTO projects (project_name, description, project_type_id, status, progress_mode, " +
                "auto_progress, manual_progress, start_date, expected_end_date, actual_end_date, " +
                "main_directory_id, sort_order, created_at, updated_at, is_deleted) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)";
        long id = executeInsertOn(conn, sql,
                p.getProjectName(), p.getDescription(), p.getProjectTypeId(),
                p.getStatus().name(), p.getProgressMode().name(),
                p.getAutoProgress(), p.getManualProgress(),
                p.getStartDate(), p.getExpectedEndDate(), p.getActualEndDate(),
                p.getMainDirectoryId(), p.getSortOrder(), now, now);
        p.setId(id);
        p.setCreatedAt(now);
        p.setUpdatedAt(now);
        return id;
    }

    /** 事务内更新项目主目录 ID（主目录设置步骤 4，设计文档 7.2）。 */
    public int updateMainDirectoryIdOn(Connection conn, long projectId, Long directoryId) {
        String now = TS.format(LocalDateTime.now());
        return executeUpdateOn(conn,
                "UPDATE projects SET main_directory_id=?, updated_at=? WHERE id=? AND is_deleted=0",
                directoryId, now, projectId);
    }

    private Project mapRow(ResultSet rs) throws SQLException {
        Project p = new Project();
        p.setId(rs.getLong("id"));
        p.setProjectName(rs.getString("project_name"));
        p.setDescription(rs.getString("description"));
        long typeId = rs.getLong("project_type_id");
        p.setProjectTypeId(rs.wasNull() ? null : typeId);
        p.setStatus(ProjectStatus.from(rs.getString("status")));
        p.setProgressMode(ProgressMode.from(rs.getString("progress_mode")));
        p.setAutoProgress(rs.getDouble("auto_progress"));
        p.setManualProgress(rs.getDouble("manual_progress"));
        p.setStartDate(rs.getString("start_date"));
        p.setExpectedEndDate(rs.getString("expected_end_date"));
        p.setActualEndDate(rs.getString("actual_end_date"));
        long dirId = rs.getLong("main_directory_id");
        p.setMainDirectoryId(rs.wasNull() ? null : dirId);
        p.setSortOrder(rs.getInt("sort_order"));
        p.setCreatedAt(rs.getString("created_at"));
        p.setUpdatedAt(rs.getString("updated_at"));
        p.setDeleted(rs.getInt("is_deleted") == 1);
        p.setDeletedAt(rs.getString("deleted_at"));
        return p;
    }
}
