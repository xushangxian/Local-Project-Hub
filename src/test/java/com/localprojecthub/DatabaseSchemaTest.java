package com.localprojecthub;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 验证建表、索引、默认数据、WAL 与版本管理（阶段 1 验收标准 1/2）。 */
class DatabaseSchemaTest extends DatabaseTestBase {

    private static final String[] EXPECTED_TABLES = {
            "project_types", "tech_stacks", "projects", "project_tech_stacks", "project_directories",
            "tasks", "milestones", "development_logs", "log_tasks", "ai_collaborations",
            "ai_suggestions", "technical_decisions", "project_materials", "project_summaries",
            "notifications", "app_settings", "backup_records", "task_milestone_relations",
            "development_log_versions", "project_summary_versions"
    };

    @Test
    void shouldCreateAllTwentyTables() throws Exception {
        Set<String> tables = new HashSet<>();
        try (Connection c = db.getConnection();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")) {
            while (rs.next()) {
                tables.add(rs.getString(1));
            }
        }
        for (String t : EXPECTED_TABLES) {
            assertTrue(tables.contains(t), "缺少数据表: " + t);
        }
        assertEquals(EXPECTED_TABLES.length, tables.size(), "表数量应为 20");
    }

    @Test
    void shouldCreateSixteenIndexes() throws Exception {
        long idxCount;
        try (Connection c = db.getConnection();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name LIKE 'idx_%'")) {
            idxCount = rs.next() ? rs.getLong(1) : 0;
        }
        assertEquals(16, idxCount, "应建立 16 个业务索引");
    }

    @Test
    void shouldEnableWarmJournalAndForeignKeys() throws Exception {
        assertEquals("wal", scalar("PRAGMA journal_mode").toLowerCase());
        assertEquals("1", scalar("PRAGMA foreign_keys"));
    }

    @Test
    void shouldSetSchemaVersion() throws Exception {
        assertEquals("1", scalar("PRAGMA user_version"));
    }

    @Test
    void shouldSeedDefaultData() throws Exception {
        assertEquals(5L, countRows("project_types"), "应初始化 5 种项目性质");
        assertEquals(14L, countRows("tech_stacks"), "应初始化 14 个技术栈");
        assertEquals(4L, countRows("app_settings"), "应初始化默认应用配置");
    }

    @Test
    void shouldPassIntegrityCheck() throws Exception {
        try (Connection c = db.getConnection()) {
            assertDoesNotThrow(() -> db.validateIntegrity(c));
        }
    }

    @Test
    void shouldRejectInvalidEnumValues() {
        assertThrows(SQLException.class, () -> {
            try (Connection c = db.getConnection(); Statement s = c.createStatement()) {
                s.execute("INSERT INTO projects (project_name, status, progress_mode, created_at, updated_at) " +
                        "VALUES ('坏状态', 'INVALID_STATUS', 'AUTO', 'x', 'x')");
            }
        }, "非法的项目状态应被 CHECK 约束拒绝");
    }

    @Test
    void shouldRejectOutOfRangeProgress() {
        assertThrows(SQLException.class, () -> {
            try (Connection c = db.getConnection(); Statement s = c.createStatement()) {
                s.execute("INSERT INTO projects (project_name, status, progress_mode, auto_progress, created_at, updated_at) " +
                        "VALUES ('越界进度', 'NOT_STARTED', 'AUTO', 101, 'x', 'x')");
            }
        }, "超出 0–100 的进度应被 CHECK 约束拒绝");
    }
}
