package com.localprojecthub.database;

import com.localprojecthub.config.AppPaths;
import com.localprojecthub.exception.DatabaseException;
import com.localprojecthub.util.SqlScriptRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * 统一管理 SQLite 数据库连接、初始化、事务与版本迁移。
 *
 * <p>设计依据：数据库设计文档 2.11/10、技术架构文档 6.1/6.3/6.4。关键策略：</p>
 * <ul>
 *   <li>每个连接都启用外键约束（PRAGMA foreign_keys=ON，SQLite 为连接级）；</li>
 *   <li>数据库级启用 WAL 日志模式、设置 busy_timeout，改善本地并发读写；</li>
 *   <li>采用单写入者策略：写事务通过写锁串行化，读操作可并发；</li>
 *   <li>结构版本用 PRAGMA user_version 管理，迁移在事务中执行、失败回滚。</li>
 * </ul>
 *
 * <p>本类为进程级单例。测试可通过 {@link #initialize(Path)} 指定临时数据库路径。</p>
 */
public final class DatabaseManager {

    private static final Logger log = LoggerFactory.getLogger(DatabaseManager.class);

    /** 当前数据库结构版本，对应 schema.sql。 */
    public static final int CURRENT_SCHEMA_VERSION = 1;

    private static final String SCHEMA_RESOURCE = "/database/schema.sql";
    private static final int DEFAULT_BUSY_TIMEOUT_MS = 5000;

    private static final DatabaseManager INSTANCE = new DatabaseManager();

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private volatile Path databasePath;
    private volatile boolean initialized;

    private DatabaseManager() {
    }

    public static DatabaseManager getInstance() {
        return INSTANCE;
    }

    /**
     * 使用指定路径初始化数据库（便于测试使用临时文件）。
     * 若数据库不存在则创建并建表、写入默认数据、设置 user_version；
     * 若已存在则检查并按需迁移。
     */
    public synchronized void initialize(Path path) {
        try {
            Path parent = path.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            this.databasePath = path.toAbsolutePath();

            try (Connection conn = newConnection()) {
                configureConnection(conn);
                applyMigrations(conn);
                int version = getUserVersion(conn);
                if (version == 0) {
                    createSchema(conn);
                    setUserVersion(conn, CURRENT_SCHEMA_VERSION);
                    log.info("数据库初始化完成（新建），结构版本 {}", CURRENT_SCHEMA_VERSION);
                } else if (version < CURRENT_SCHEMA_VERSION) {
                    migrate(conn, version, CURRENT_SCHEMA_VERSION);
                } else if (version > CURRENT_SCHEMA_VERSION) {
                    throw new DatabaseException(
                            "数据库版本(" + version + ")高于应用支持版本(" + CURRENT_SCHEMA_VERSION + ")，请升级应用");
                } else {
                    log.info("数据库已存在，结构版本 {}，无需迁移", version);
                }
                validateIntegrity(conn);
            }
            this.initialized = true;
        } catch (IOException | SQLException e) {
            throw new DatabaseException("数据库初始化失败: " + path, e);
        }
    }

    /** 使用默认应用数据目录初始化。 */
    public void initialize() {
        try {
            AppPaths.ensureDirectories();
        } catch (IOException e) {
            throw new DatabaseException("创建应用数据目录失败", e);
        }
        initialize(AppPaths.databaseFile());
    }

    /** 获取一个新连接。调用方负责关闭（建议使用 try-with-resources）。 */
    public Connection getConnection() {
        if (!initialized) {
            throw new DatabaseException("数据库尚未初始化，请先调用 initialize()");
        }
        try {
            Connection conn = newConnection();
            configureConnection(conn);
            return conn;
        } catch (SQLException e) {
            throw new DatabaseException("获取数据库连接失败", e);
        }
    }

    private Connection newConnection() throws SQLException {
        if (databasePath == null) {
            throw new SQLException("数据库路径未设置");
        }
        return DriverManager.getConnection("jdbc:sqlite:" + databasePath);
    }

    /** 对单个连接启用外键与 busy_timeout。WAL 模式为数据库级，只在初始化时设置。 */
    private void configureConnection(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON");
            stmt.execute("PRAGMA busy_timeout = " + DEFAULT_BUSY_TIMEOUT_MS);
        }
    }

    private void applyMigrations(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA journal_mode = WAL")) {
            if (rs.next()) {
                log.debug("SQLite journal_mode = {}", rs.getString(1));
            }
        }
    }

    private void createSchema(Connection conn) throws SQLException {
        lock.writeLock().lock();
        try {
            conn.setAutoCommit(false);
            try {
                SqlScriptRunner.execute(conn, SCHEMA_RESOURCE);
                conn.commit();
            } catch (IOException | SQLException e) {
                conn.rollback();
                throw new DatabaseException("执行建表脚本失败，已回滚", e);
            } finally {
                conn.setAutoCommit(true);
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * 逐版本迁移的扩展点。当前仅有版本 1（基线），后续在此按 fromVersion 分支添加迁移步骤。
     * 迁移在事务中执行，任一步失败即回滚并抛出异常（禁止删库重建掩盖失败）。
     */
    private void migrate(Connection conn, int fromVersion, int toVersion) throws SQLException {
        lock.writeLock().lock();
        try {
            conn.setAutoCommit(false);
            try {
                for (int v = fromVersion + 1; v <= toVersion; v++) {
                    // 未来版本迁移脚本入口：switch (v) { case 2: ...; }
                    setUserVersion(conn, v);
                    log.info("数据库迁移至版本 {}", v);
                }
                conn.commit();
            } catch (RuntimeException e) {
                conn.rollback();
                throw new DatabaseException("数据库迁移失败，已回滚，原库保留", e);
            } finally {
                conn.setAutoCommit(true);
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * 在事务中执行写操作，保证原子性与单写入者串行化。
     * 回调抛异常时回滚；正常返回时提交。
     */
    public <T> T inTransaction(TransactionCallback<T> callback) {
        lock.writeLock().lock();
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = callback.execute(conn);
                conn.commit();
                return result;
            } catch (Exception e) {
                conn.rollback();
                throw (e instanceof DatabaseException de) ? de : new DatabaseException("事务执行失败，已回滚", e);
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new DatabaseException("事务连接处理失败", e);
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** SQLite 完整性校验（PRAGMA integrity_check）。 */
    public void validateIntegrity(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA integrity_check")) {
            if (!rs.next() || !"ok".equalsIgnoreCase(rs.getString(1))) {
                String detail = rs.next() ? rs.getString(1) : "未知错误";
                throw new DatabaseException("数据库完整性校验失败: " + detail);
            }
        }
    }

    /** 读取当前结构版本（PRAGMA user_version）。 */
    private int getUserVersion(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA user_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private void setUserVersion(Connection conn, int version) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA user_version = " + version);
        }
    }

    /** 当前数据库文件路径（初始化后可用）。 */
    public Path getDatabasePath() {
        return databasePath;
    }

    public boolean isInitialized() {
        return initialized;
    }

    // ===== 备份/恢复支持（阶段七） =====

    /** 将 WAL 日志归并到主数据库文件，保证备份得到一致快照。 */
    public void checkpoint() {
        if (!initialized || databasePath == null) {
            return;
        }
        try (Connection conn = newConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA wal_checkpoint(TRUNCATE)")) {
            if (rs.next()) {
                log.debug("WAL checkpoint: busy={} log={} checkpointed={}",
                        rs.getInt(1), rs.getInt(2), rs.getInt(3));
            }
        } catch (SQLException e) {
            throw new DatabaseException("WAL 归并失败", e);
        }
    }

    /** 读取指定数据库文件的结构版本（PRAGMA user_version），用于备份版本兼容检查。 */
    public static int readUserVersion(Path dbFile) {
        if (dbFile == null || !Files.exists(dbFile)) {
            throw new DatabaseException("数据库文件不存在: " + dbFile);
        }
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.toAbsolutePath());
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA user_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new DatabaseException("读取数据库版本失败: " + dbFile, e);
        }
    }

    /** 对指定数据库文件做完整性校验（PRAGMA integrity_check），不依赖单例初始化状态。 */
    public static void validateFileIntegrity(Path dbFile) {
        if (dbFile == null || !Files.exists(dbFile)) {
            throw new DatabaseException("数据库文件不存在: " + dbFile);
        }
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.toAbsolutePath());
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA integrity_check")) {
            if (!rs.next() || !"ok".equalsIgnoreCase(rs.getString(1))) {
                String detail = rs.next() ? rs.getString(1) : "未知错误";
                throw new DatabaseException("数据库完整性校验失败: " + detail);
            }
        } catch (SQLException e) {
            throw new DatabaseException("数据库完整性校验异常: " + dbFile, e);
        }
    }

    /**
     * 用已校验的数据库文件原子替换当前数据库（阶段七恢复）。
     *
     * <p>调用方须在替换前自行创建当前库的安全备份。本方法在替换时重新获取写锁，
     * 先重置单例，再用源文件覆盖目标文件（优先 ATOMIC_MOVE，失败则普通 MOVE），
     * 最后重新初始化以恢复连接与结构校验。若覆盖或初始化失败，抛出异常。</p>
     */
    public synchronized void restoreFrom(Path verifiedDbFile) {
        if (verifiedDbFile == null || !Files.exists(verifiedDbFile)) {
            throw new DatabaseException("待恢复的数据库文件不存在: " + verifiedDbFile);
        }
        Path target = this.databasePath;
        if (target == null) {
            throw new DatabaseException("当前数据库路径未设置，无法恢复");
        }
        lock.writeLock().lock();
        try {
            // 释放旧连接持有的文件句柄（SQLite 连接随操作关闭；此处仅重置状态标记）
            this.initialized = false;
            Files.createDirectories(target.toAbsolutePath().getParent());
            try {
                Files.move(verifiedDbFile, target,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(verifiedDbFile, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            // 重新初始化（建索引/校验完整性），路径不变
            initialize(target);
            log.info("数据库已从备份恢复: {}", target);
        } catch (IOException | RuntimeException e) {
            throw new DatabaseException("数据库恢复失败: " + e.getMessage(), e);
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** 仅供测试：重置单例状态，使其可重新初始化到另一路径。 */
    synchronized void resetForTest() {
        this.databasePath = null;
        this.initialized = false;
    }

    @FunctionalInterface
    public interface TransactionCallback<T> {
        T execute(Connection connection) throws Exception;
    }
}
