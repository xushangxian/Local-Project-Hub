package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.TechStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** 技术栈数据访问对象（数据库设计文档 4.2、4.4）。 */
public class TechStackDao extends BaseDao<TechStack> {

    private static final Logger log = LoggerFactory.getLogger(TechStackDao.class);
    private static final String COLUMNS = "id, stack_name, category, description, created_at";

    public TechStackDao(DatabaseManager db) {
        super(db, log);
    }

    public List<TechStack> findAll() {
        return queryList("SELECT " + COLUMNS + " FROM tech_stacks ORDER BY id", this::mapRow);
    }

    /** 查询项目已关联的技术栈。 */
    public List<TechStack> findByProject(long projectId) {
        return queryList("SELECT t." + COLUMNS.replace(", ", ", t.") +
                        " FROM project_tech_stacks pts JOIN tech_stacks t ON pts.tech_stack_id = t.id " +
                        "WHERE pts.project_id=? ORDER BY t.id", this::mapRow, projectId);
    }

    /** 事务内替换项目技术栈：先删旧关联再插新关联（复用同一连接）。 */
    public void replaceProjectTechStacksOn(Connection conn, long projectId, List<Long> techStackIds) {
        executeUpdateOn(conn, "DELETE FROM project_tech_stacks WHERE project_id=?", projectId);
        if (techStackIds != null) {
            for (Long stackId : techStackIds) {
                executeUpdateOn(conn,
                        "INSERT OR IGNORE INTO project_tech_stacks (project_id, tech_stack_id) VALUES (?, ?)",
                        projectId, stackId);
            }
        }
    }

    private TechStack mapRow(ResultSet rs) throws SQLException {
        TechStack t = new TechStack();
        t.setId(rs.getLong("id"));
        t.setStackName(rs.getString("stack_name"));
        t.setCategory(rs.getString("category"));
        t.setDescription(rs.getString("description"));
        t.setCreatedAt(rs.getString("created_at"));
        return t;
    }
}
