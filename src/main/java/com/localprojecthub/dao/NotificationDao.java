package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;
import com.localprojecthub.model.Notification;
import com.localprojecthub.model.enums.NotificationType;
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
 * 通知 DAO（数据库设计文档 4.15、DB-14、DB-23）。
 *
 * <p>dedup_key 去重条件持续期间的通知；条件解除后由 Service 删除该 key 的通知，
 * 使条件再次满足时能产生新通知。</p>
 */
public class NotificationDao extends BaseDao<Notification> {

    private static final Logger log = LoggerFactory.getLogger(NotificationDao.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String COLUMNS =
            "id, project_id, task_id, notification_type, title, content, is_read, dedup_key, created_at, read_at";

    public NotificationDao(DatabaseManager db) {
        super(db, log);
    }

    /** 插入通知；dedup_key 唯一性由 Service 保证（先查存在性）。 */
    public long insert(Notification n) {
        String now = TS.format(LocalDateTime.now());
        long id = executeInsert(
                "INSERT INTO notifications (project_id, task_id, notification_type, title, content, " +
                        "is_read, dedup_key, created_at) VALUES (?, ?, ?, ?, ?, 0, ?, ?)",
                nullableLong(n.getProjectId()), nullableLong(n.getTaskId()),
                n.getNotificationType().name(), n.getTitle(), n.getContent(), n.getDedupKey(), now);
        n.setId(id);
        n.setCreatedAt(now);
        return id;
    }

    /** 按 dedup_key 判断通知是否已存在（去重查询）。 */
    public boolean existsByDedupKey(String dedupKey) {
        if (dedupKey == null) {
            return false;
        }
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT 1 FROM notifications WHERE dedup_key=? LIMIT 1")) {
            ps.setString(1, dedupKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DatabaseException("查询通知去重键失败", e);
        }
    }

    /** 删除指定 dedup_key 的通知（条件解除后调用，允许再次产生）。 */
    public int deleteByDedupKey(String dedupKey) {
        if (dedupKey == null) {
            return 0;
        }
        return executeUpdate("DELETE FROM notifications WHERE dedup_key=?", dedupKey);
    }

    /** 查询以某前缀开头的全部 dedup_key（用于条件解除时清理失效通知）。 */
    public List<String> findDedupKeysByPrefix(String prefix) {
        if (prefix == null) {
            return List.of();
        }
        // 使用 LIKE 前缀匹配；前缀本身不含通配符
        return queryList("SELECT dedup_key FROM notifications WHERE dedup_key LIKE ?",
                rs -> rs.getString("dedup_key"), prefix + "%");
    }

    /** 全部通知，未读优先、创建时间倒序。 */
    public List<Notification> findAll() {
        return queryList("SELECT " + COLUMNS + " FROM notifications " +
                "ORDER BY is_read ASC, created_at DESC, id DESC", this::mapRow);
    }

    public List<Notification> findUnread() {
        return queryList("SELECT " + COLUMNS + " FROM notifications WHERE is_read=0 " +
                "ORDER BY created_at DESC", this::mapRow);
    }

    public long countUnread() {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT COUNT(*) FROM notifications WHERE is_read=0");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new DatabaseException("统计未读通知失败", e);
        }
    }

    public Notification findById(long id) {
        return queryOne("SELECT " + COLUMNS + " FROM notifications WHERE id=?", this::mapRow, id);
    }

    /** 标记已读。 */
    public int markRead(long id) {
        String now = TS.format(LocalDateTime.now());
        return executeUpdate("UPDATE notifications SET is_read=1, read_at=? WHERE id=? AND is_read=0", now, id);
    }

    /** 全部标记已读，返回受影响行数。 */
    public int markAllRead() {
        String now = TS.format(LocalDateTime.now());
        return executeUpdate("UPDATE notifications SET is_read=1, read_at=? WHERE is_read=0", now);
    }

    public int delete(long id) {
        return executeUpdate("DELETE FROM notifications WHERE id=?", id);
    }

    private Object nullableLong(Long value) {
        return value; // BaseDao.bindParams 处理 null 与 Long
    }

    private Notification mapRow(ResultSet rs) throws SQLException {
        Notification n = new Notification();
        n.setId(rs.getLong("id"));
        long pid = rs.getLong("project_id");
        n.setProjectId(rs.wasNull() ? null : pid);
        long tid = rs.getLong("task_id");
        n.setTaskId(rs.wasNull() ? null : tid);
        n.setNotificationType(NotificationType.from(rs.getString("notification_type")));
        n.setTitle(rs.getString("title"));
        n.setContent(rs.getString("content"));
        n.setRead(rs.getInt("is_read") == 1);
        n.setDedupKey(rs.getString("dedup_key"));
        n.setCreatedAt(rs.getString("created_at"));
        n.setReadAt(rs.getString("read_at"));
        return n;
    }
}
