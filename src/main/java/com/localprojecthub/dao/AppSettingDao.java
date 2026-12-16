package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 应用设置 DAO（数据库设计文档 4.16 app_settings 表）。
 * 用于保存用户偏好，如默认项目列表视图（FR-LIST-003 建议保存）。
 */
public class AppSettingDao extends BaseDao<Object> {

    private static final Logger log = LoggerFactory.getLogger(AppSettingDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    public static final String KEY_DEFAULT_PROJECT_VIEW = "default_project_view";

    public AppSettingDao(DatabaseManager db) {
        super(db, log);
    }

    public String get(String key) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT setting_value FROM app_settings WHERE setting_key=?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("setting_value") : null;
            }
        } catch (SQLException e) {
            throw new DatabaseException("读取设置失败: " + key, e);
        }
    }

    /** 写入或更新设置（UPSERT）。 */
    public void set(String key, String value) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO app_settings (setting_key, setting_value, updated_at) VALUES (?, ?, ?) " +
                             "ON CONFLICT(setting_key) DO UPDATE SET setting_value=excluded.setting_value, " +
                             "updated_at=excluded.updated_at")) {
            ps.setString(1, key);
            ps.setString(2, value);
            ps.setString(3, TS.format(LocalDateTime.now()));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("写入设置失败: " + key, e);
        }
    }
}
