package com.localprojecthub.service;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.DatabaseException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * 项目自动进度计算服务（设计文档 2.1 / 7.1，技术架构文档 5.3）。
 *
 * <p>规则：所有有效任务等权；有效任务 = 未逻辑删除 且 状态≠CANCELLED；
 * 进度 = 已完成有效任务数 / 有效任务总数 × 100；无有效任务时为 0。
 * 内部保存精确值，界面展示时四舍五入为整数。</p>
 */
public class ProgressService extends BaseService {

    public ProgressService(DatabaseManager db) {
        super(db);
    }

    /** 计算项目自动进度（0–100 的精确值）。 */
    public double calculateAutoProgress(long projectId) {
        String sql = "SELECT COUNT(*) AS total, " +
                "SUM(CASE WHEN status='COMPLETED' THEN 1 ELSE 0 END) AS done " +
                "FROM tasks WHERE project_id=? AND is_deleted=0 AND status<>'CANCELLED'";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, projectId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int total = rs.getInt("total");
                    if (total == 0) {
                        return 0.0;
                    }
                    int done = rs.getInt("done");
                    return done * 100.0 / total;
                }
                return 0.0;
            }
        } catch (SQLException e) {
            throw new DatabaseException("计算项目自动进度失败: projectId=" + projectId, e);
        }
    }

    /** 重新计算并写回 projects.auto_progress。 */
    public double refreshAutoProgress(long projectId) {
        double progress = calculateAutoProgress(projectId);
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE projects SET auto_progress=?, updated_at=strftime('%Y-%m-%dT%H:%M:%S','now') WHERE id=?")) {
            ps.setDouble(1, progress);
            ps.setLong(2, projectId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("写回项目自动进度失败: projectId=" + projectId, e);
        }
        return progress;
    }

    /** 界面展示用：四舍五入为整数百分比。 */
    public int displayPercent(double progress) {
        return (int) Math.round(progress);
    }
}
