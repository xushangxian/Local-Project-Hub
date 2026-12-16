package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.ProjectMaterial;
import com.localprojecthub.model.enums.AvailabilityStatus;
import com.localprojecthub.model.enums.MaterialType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 项目资料 DAO（数据库设计文档 4.13）。
 *
 * <p>只保存文件路径，不复制原件；路径失效只更新 availability_status，不删除记录。</p>
 */
public class ProjectMaterialDao extends BaseDao<ProjectMaterial> {

    private static final Logger log = LoggerFactory.getLogger(ProjectMaterialDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, project_id, material_name, material_path, material_type, description, " +
            "availability_status, created_at, updated_at";

    public ProjectMaterialDao(DatabaseManager db) {
        super(db, log);
    }

    public long insert(ProjectMaterial m) {
        String now = TS.format(LocalDateTime.now());
        long id = executeInsert(
                "INSERT INTO project_materials (project_id, material_name, material_path, material_type, " +
                        "description, availability_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                m.getProjectId(), m.getMaterialName(), m.getMaterialPath(), m.getMaterialType().name(),
                m.getDescription(), m.getAvailabilityStatus().name(), now, now);
        m.setId(id);
        m.setCreatedAt(now);
        m.setUpdatedAt(now);
        return id;
    }

    public int update(ProjectMaterial m) {
        String now = TS.format(LocalDateTime.now());
        int rows = executeUpdate(
                "UPDATE project_materials SET material_name=?, material_path=?, material_type=?, " +
                        "description=?, availability_status=?, updated_at=? WHERE id=?",
                m.getMaterialName(), m.getMaterialPath(), m.getMaterialType().name(),
                m.getDescription(), m.getAvailabilityStatus().name(), now, m.getId());
        m.setUpdatedAt(now);
        return rows;
    }

    /** 只更新可用性状态（路径校验结果）。 */
    public int updateAvailabilityOn(Connection conn, long id, AvailabilityStatus status) {
        return executeUpdateOn(conn,
                "UPDATE project_materials SET availability_status=?, updated_at=? WHERE id=?",
                status.name(), TS.format(LocalDateTime.now()), id);
    }

    public int updateAvailability(long id, AvailabilityStatus status) {
        return executeUpdate(
                "UPDATE project_materials SET availability_status=?, updated_at=? WHERE id=?",
                status.name(), TS.format(LocalDateTime.now()), id);
    }

    public ProjectMaterial findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM project_materials WHERE id=?", this::mapRow, id);
    }

    public List<ProjectMaterial> findByProject(long projectId) {
        return queryList("SELECT " + COLUMNS + " FROM project_materials WHERE project_id=? " +
                "ORDER BY id DESC", this::mapRow, projectId);
    }

    /** 全部未删除项目的最近资料（首页最近添加资料用）。 */
    public List<ProjectMaterial> findRecent(int limit) {
        return queryList("SELECT " + COLUMNS + " FROM project_materials m " +
                "WHERE EXISTS (SELECT 1 FROM projects p WHERE p.id=m.project_id AND p.is_deleted=0) " +
                "ORDER BY m.created_at DESC, m.id DESC LIMIT ?", this::mapRow, limit);
    }

    /** 物理删除资料记录（不触碰原始文件）。 */
    public int delete(long id) {
        return executeUpdate("DELETE FROM project_materials WHERE id=?", id);
    }

    private ProjectMaterial mapRow(ResultSet rs) throws SQLException {
        ProjectMaterial m = new ProjectMaterial();
        m.setId(rs.getLong("id"));
        m.setProjectId(rs.getLong("project_id"));
        m.setMaterialName(rs.getString("material_name"));
        m.setMaterialPath(rs.getString("material_path"));
        m.setMaterialType(MaterialType.from(rs.getString("material_type")));
        m.setDescription(rs.getString("description"));
        m.setAvailabilityStatus(AvailabilityStatus.from(rs.getString("availability_status")));
        m.setCreatedAt(rs.getString("created_at"));
        m.setUpdatedAt(rs.getString("updated_at"));
        return m;
    }
}
