package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;
import org.slf4j.Logger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO 基类：提供数据库连接、参数绑定、查询遍历等通用辅助。
 *
 * <p>不做"万能 CRUD"抽象——各业务表字段差异大，具体 DAO 负责自己的 SQL，
 * 本基类只消除重复的样板代码。所有 DAO 统一通过 DatabaseManager 获取连接（架构文档 6.2）。</p>
 *
 * @param <T> 实体类型
 */
public abstract class BaseDao<T> {

    protected final DatabaseManager db;
    protected final Logger log;

    protected BaseDao(DatabaseManager db, Logger log) {
        this.db = db;
        this.log = log;
    }

    /** 设置 PreparedStatement 中的可空 Long 参数。 */
    protected void setNullableLong(PreparedStatement ps, int index, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(index, java.sql.Types.INTEGER);
        } else {
            ps.setLong(index, value);
        }
    }

    /** 设置可空字符串参数。 */
    protected void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null) {
            ps.setNull(index, java.sql.Types.VARCHAR);
        } else {
            ps.setString(index, value);
        }
    }

    /** 执行查询并用 mapper 逐行映射为实体列表。 */
    protected <R> List<R> queryList(String sql, RowMapper<R> mapper, Object... params) {
        List<R> result = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapper.map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("查询失败: " + sql, e);
        }
        return result;
    }

    /** 查询单个实体，无结果返回 null。 */
    protected <R> R queryOne(String sql, RowMapper<R> mapper, Object... params) {
        List<R> rows = queryList(sql, mapper, params);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 执行更新/插入/删除，返回受影响行数。 */
    protected int executeUpdate(String sql, Object... params) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("执行更新失败: " + sql, e);
        }
    }

    /** 执行插入并返回自动生成的主键。 */
    protected long executeInsert(String sql, Object... params) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindParams(ps, params);
            int affected = ps.executeUpdate();
            if (affected == 0) {
                throw new DatabaseException("插入未影响任何行");
            }
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            throw new DatabaseException("插入成功但未获取到生成的主键");
        } catch (SQLException e) {
            throw new DatabaseException("执行插入失败: " + sql, e);
        }
    }

    // ===== 接受外部 Connection 的辅助方法：用于事务内多步共用同一连接，保证原子性 =====

    /** 在给定连接上执行更新（事务内使用），不关闭连接。 */
    protected int executeUpdateOn(Connection conn, String sql, Object... params) {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("执行更新失败: " + sql, e);
        }
    }

    /** 在给定连接上执行插入并返回主键（事务内使用），不关闭连接。 */
    protected long executeInsertOn(Connection conn, String sql, Object... params) {
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindParams(ps, params);
            int affected = ps.executeUpdate();
            if (affected == 0) {
                throw new DatabaseException("插入未影响任何行");
            }
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            throw new DatabaseException("插入成功但未获取到生成的主键");
        } catch (SQLException e) {
            throw new DatabaseException("执行插入失败: " + sql, e);
        }
    }

    /** 在给定连接上查询列表（事务内使用），不关闭连接。 */
    protected <R> List<R> queryListOn(Connection conn, String sql, RowMapper<R> mapper, Object... params) {
        List<R> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapper.map(rs));
                }
            }
        } catch (SQLException e) {
            throw new DatabaseException("查询失败: " + sql, e);
        }
        return result;
    }

    /** 在给定连接上查询单个实体（事务内使用），不关闭连接。 */
    protected <R> R queryOneOn(Connection conn, String sql, RowMapper<R> mapper, Object... params) {
        List<R> rows = queryListOn(conn, sql, mapper, params);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void bindParams(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            if (p == null) {
                ps.setNull(i + 1, java.sql.Types.NULL);
            } else if (p instanceof Long l) {
                ps.setLong(i + 1, l);
            } else if (p instanceof Integer n) {
                ps.setInt(i + 1, n);
            } else if (p instanceof Double d) {
                ps.setDouble(i + 1, d);
            } else if (p instanceof Boolean b) {
                ps.setInt(i + 1, b ? 1 : 0);
            } else {
                ps.setString(i + 1, p.toString());
            }
        }
    }

    @FunctionalInterface
    protected interface RowMapper<R> {
        R map(ResultSet rs) throws SQLException;
    }
}
