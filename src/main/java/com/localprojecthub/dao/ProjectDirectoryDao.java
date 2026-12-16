package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;
import com.localprojecthub.model.ProjectDirectory;
import com.localprojecthub.model.enums.AvailabilityStatus;
import com.localprojecthub.model.enums.UsageType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 项目目录数据访问对象（数据库设计文档 4.5、7.2）。
 *
 * <p>提供两类方法：</p>
 * <ul>
 *   <li>常规方法：自行获取连接，适合单条读写；</li>
 *   <li>接受 {@link Connection} 的 On 方法：复用外部连接，供主目录设置等事务编排使用。</li>
 * </ul>
 * <p>移除目录关联为物理删除记录（磁盘文件不动），这符合"不删除用户原始目录"的设计。</p>
 */
public class ProjectDirectoryDao extends BaseDao<ProjectDirectory> {

    private static final Logger log = LoggerFactory.getLogger(ProjectDirectoryDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private static final String SELECT_COLUMNS =
            "id, project_id, directory_name, directory_path, usage_type, is_main, " +
            "availability_status, created_at, updated_at";

    public ProjectDirectoryDao(DatabaseManager db) {
        super(db, log);
    }

    public long insert(ProjectDirectory d) {
        String now = TS.format(LocalDateTime.now());
        String sql = "INSERT INTO project_directories (project_id, directory_name, directory_path, " +
                "usage_type, is_main, availability_status, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        long id = executeInsert(sql,
                d.getProjectId(), d.getDirectoryName(), d.getDirectoryPath(),
                d.getUsageType().name(), d.isMain() ? 1 : 0,
                d.getAvailabilityStatus().name(), now, now);
        d.setId(id);
        d.setCreatedAt(now);
        d.setUpdatedAt(now);
        return id;
    }

    /** 事务内插入目录，复用传入连接。 */
    public long insertOn(Connection conn, ProjectDirectory d) {
        String now = TS.format(LocalDateTime.now());
        String sql = "INSERT INTO project_directories (project_id, directory_name, directory_path, " +
                "usage_type, is_main, availability_status, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        long id = executeInsertOn(conn, sql,
                d.getProjectId(), d.getDirectoryName(), d.getDirectoryPath(),
                d.getUsageType().name(), d.isMain() ? 1 : 0,
                d.getAvailabilityStatus().name(), now, now);
        d.setId(id);
        d.setCreatedAt(now);
        d.setUpdatedAt(now);
        return id;
    }

    public int update(ProjectDirectory d) {
        String now = TS.format(LocalDateTime.now());
        String sql = "UPDATE project_directories SET directory_name=?, directory_path=?, usage_type=?, " +
                "availability_status=?, updated_at=? WHERE id=?";
        int rows = executeUpdate(sql,
                d.getDirectoryName(), d.getDirectoryPath(), d.getUsageType().name(),
                d.getAvailabilityStatus().name(), now, d.getId());
        d.setUpdatedAt(now);
        return rows;
    }

    /** 重新关联路径：只更新路径、名称、用途与状态（由 Service 校验有效性）。 */
    public int updatePathOn(Connection conn, long id, String name, String path,
                            UsageType usageType, AvailabilityStatus status) {
        String now = TS.format(LocalDateTime.now());
        return executeUpdateOn(conn,
                "UPDATE project_directories SET directory_name=?, directory_path=?, usage_type=?, " +
                        "availability_status=?, updated_at=? WHERE id=?",
                name, path, usageType.name(), status.name(), now, id);
    }

    public ProjectDirectory findById(long id) {
        return queryOne("SELECT " + SELECT_COLUMNS + " FROM project_directories WHERE id=?",
                this::mapRow, id);
    }

    public ProjectDirectory findByIdOn(Connection conn, long id) {
        return queryOneOn(conn, "SELECT " + SELECT_COLUMNS + " FROM project_directories WHERE id=?",
                this::mapRow, id);
    }

    /** 查询项目全部目录；主目录排在最前。 */
    public List<ProjectDirectory> findByProject(long projectId) {
        return queryList("SELECT " + SELECT_COLUMNS + " FROM project_directories WHERE project_id=? " +
                "ORDER BY is_main DESC, id ASC", this::mapRow, projectId);
    }

    public List<ProjectDirectory> findByProjectOn(Connection conn, long projectId) {
        return queryListOn(conn, "SELECT " + SELECT_COLUMNS + " FROM project_directories WHERE project_id=? " +
                "ORDER BY is_main DESC, id ASC", this::mapRow, projectId);
    }

    /** 查询项目主目录（is_main=1），无则 null。 */
    public ProjectDirectory findMainByProject(long projectId) {
        return queryOne("SELECT " + SELECT_COLUMNS + " FROM project_directories WHERE project_id=? AND is_main=1",
                this::mapRow, projectId);
    }

    /** 移除目录关联：物理删除记录，磁盘文件不动。 */
    public int delete(long id) {
        return executeUpdate("DELETE FROM project_directories WHERE id=?", id);
    }

    public int deleteOn(Connection conn, long id) {
        return executeUpdateOn(conn, "DELETE FROM project_directories WHERE id=?", id);
    }

    /** 清除项目下所有目录的主目录标记（事务内使用，设计文档 7.2 步骤 2）。 */
    public int clearMainFlagsOn(Connection conn, long projectId) {
        return executeUpdateOn(conn,
                "UPDATE project_directories SET is_main=0, updated_at=? WHERE project_id=? AND is_main=1",
                TS.format(LocalDateTime.now()), projectId);
    }

    /** 将指定目录设为主目录（事务内使用，设计文档 7.2 步骤 3）。 */
    public int setMainFlagOn(Connection conn, long directoryId) {
        return executeUpdateOn(conn,
                "UPDATE project_directories SET is_main=1, updated_at=? WHERE id=?",
                TS.format(LocalDateTime.now()), directoryId);
    }

    /** 更新目录可用性状态（有效性检查结果）。 */
    public int updateAvailability(long id, AvailabilityStatus status) {
        return executeUpdate("UPDATE project_directories SET availability_status=?, updated_at=? WHERE id=?",
                status.name(), TS.format(LocalDateTime.now()), id);
    }

    public int countByProject(long projectId) {
        try (Connection conn = db.getConnection();
             java.sql.PreparedStatement ps = conn.prepareStatement(
                     "SELECT COUNT(*) FROM project_directories WHERE project_id=?")) {
            ps.setLong(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw new DatabaseException("统计项目目录数量失败", e);
        }
    }

    private ProjectDirectory mapRow(ResultSet rs) throws SQLException {
        ProjectDirectory d = new ProjectDirectory();
        d.setId(rs.getLong("id"));
        d.setProjectId(rs.getLong("project_id"));
        d.setDirectoryName(rs.getString("directory_name"));
        d.setDirectoryPath(rs.getString("directory_path"));
        d.setUsageType(UsageType.from(rs.getString("usage_type")));
        d.setMain(rs.getInt("is_main") == 1);
        d.setAvailabilityStatus(AvailabilityStatus.from(rs.getString("availability_status")));
        d.setCreatedAt(rs.getString("created_at"));
        d.setUpdatedAt(rs.getString("updated_at"));
        return d;
    }
}
