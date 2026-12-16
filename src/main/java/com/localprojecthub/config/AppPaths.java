package com.localprojecthub.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 应用数据目录与关键文件路径的统一配置。
 *
 * <p>数据库、日志、备份均位于当前用户的数据目录下（Windows 为 %APPDATA%\Local Project Hub），
 * 与程序安装目录分离，避免 UAC 权限问题。路径全部集中在此类，便于测试时替换为临时目录。</p>
 */
public final class AppPaths {

    private static final String APP_DIR_NAME = "Local Project Hub";
    private static final String DB_FILE_NAME = "local_project_hub.db";

    /** 当前用户的应用数据根目录：%APPDATA%\Local Project Hub；非 Windows 回退到 user.home。 */
    public static Path appDataDir() {
        String appData = System.getenv("APPDATA");
        Path base;
        if (appData != null && !appData.isBlank()) {
            base = Paths.get(appData);
        } else {
            base = Paths.get(System.getProperty("user.home"), ".local-project-hub");
        }
        return base.resolve(APP_DIR_NAME);
    }

    /** 数据库文件完整路径。 */
    public static Path databaseFile() {
        return appDataDir().resolve(DB_FILE_NAME);
    }

    /** 日志目录。 */
    public static Path logsDir() {
        return appDataDir().resolve("logs");
    }

    /** 备份目录。 */
    public static Path backupsDir() {
        return appDataDir().resolve("backups");
    }

    /** 确保应用所需目录全部存在。 */
    public static void ensureDirectories() throws IOException {
        Files.createDirectories(appDataDir());
        Files.createDirectories(logsDir());
        Files.createDirectories(backupsDir());
    }

    private AppPaths() {
    }
}
