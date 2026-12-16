package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.ProjectType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** 项目性质数据访问对象（数据库设计文档 4.1）。 */
public class ProjectTypeDao extends BaseDao<ProjectType> {

    private static final Logger log = LoggerFactory.getLogger(ProjectTypeDao.class);
    private static final String COLUMNS = "id, type_name, description, created_at";

    public ProjectTypeDao(DatabaseManager db) {
        super(db, log);
    }

    public List<ProjectType> findAll() {
        return queryList("SELECT " + COLUMNS + " FROM project_types ORDER BY id", this::mapRow);
    }

    public ProjectType findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM project_types WHERE id=?", this::mapRow, id);
    }

    private ProjectType mapRow(ResultSet rs) throws SQLException {
        ProjectType t = new ProjectType();
        t.setId(rs.getLong("id"));
        t.setTypeName(rs.getString("type_name"));
        t.setDescription(rs.getString("description"));
        t.setCreatedAt(rs.getString("created_at"));
        return t;
    }
}
