package com.localprojecthub;

import com.localprojecthub.database.DatabaseManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * 数据库测试基类：每个测试使用独立的临时数据库文件（架构文档 5.4 临时 SQLite 数据库），
 * 避免污染用户真实数据，并在测试后递归清理临时目录。
 */
abstract class DatabaseTestBase {

    protected DatabaseManager db;
    protected Path tempDbFile;
    protected Path tempDir;

    @BeforeEach
    void setUpDb() throws Exception {
        tempDir = Files.createTempDirectory("lph-db-test-");
        tempDbFile = tempDir.resolve("test.db");
        resetManagerViaReflection();
        db = DatabaseManager.getInstance();
        db.initialize(tempDbFile);
    }

    @AfterEach
    void tearDownDb() throws Exception {
        resetManagerViaReflection();
        try (Stream<Path> paths = Files.walk(tempDir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (Exception ignored) {
                    // 清理失败不影响测试结果
                }
            });
        }
    }

    protected void resetManagerViaReflection() throws Exception {
        // resetForTest 为包可见，通过反射调用以适配测试位于不同包的场景
        var method = DatabaseManager.class.getDeclaredMethod("resetForTest");
        method.setAccessible(true);
        method.invoke(DatabaseManager.getInstance());
    }

    protected long countRows(String table) throws Exception {
        try (Connection c = db.getConnection();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM " + table)) {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    protected String scalar(String sql) throws Exception {
        try (Connection c = db.getConnection();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }
}
