package com.localprojecthub.dao;

import com.localprojecthub.database.DatabaseManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * AI 分析建议表的最小 DAO（数据库设计文档 4.11）。
 *
 * <p>阶段五仅用于首页「待处理 AI 建议」入口与通知计数；完整的 AI 建议管理
 * 在阶段六实现。表结构已由 schema.sql 建好。</p>
 */
public class AiSuggestionDao extends BaseDao<Object> {

    private static final Logger log = LoggerFactory.getLogger(AiSuggestionDao.class);

    public AiSuggestionDao(DatabaseManager db) {
        super(db, log);
    }

    /** 待处理（PENDING）建议总数（仅未删除项目）。 */
    public long countPending() {
        return count("SELECT COUNT(*) FROM ai_suggestions s " +
                "WHERE s.status='PENDING' AND EXISTS (SELECT 1 FROM projects p " +
                "WHERE p.id=s.project_id AND p.is_deleted=0)");
    }

    /** 各未删除、非暂停项目的待处理建议数列表：projectId -> count。 */
    public List<long[]> countPendingByProject() {
        List<long[]> rows = new ArrayList<>();
        String sql = "SELECT s.project_id, COUNT(*) AS c FROM ai_suggestions s " +
                "JOIN projects p ON p.id=s.project_id " +
                "WHERE s.status='PENDING' AND p.is_deleted=0 AND p.status<>'PAUSED' " +
                "GROUP BY s.project_id";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(new long[]{rs.getLong("project_id"), rs.getLong("c")});
            }
        } catch (SQLException e) {
            throw new com.localprojecthub.exception.DatabaseException("统计待处理 AI 建议失败", e);
        }
        return rows;
    }

    private long count(String sql) {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        } catch (SQLException e) {
            throw new com.localprojecthub.exception.DatabaseException("统计待处理 AI 建议失败", e);
        }
    }
}
