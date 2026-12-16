package com.localprojecthub.service;

import com.localprojecthub.ai.AIProviderConfig;
import com.localprojecthub.ai.ApiKeyStore;
import com.localprojecthub.ai.WindowsCredentialApiKeyStore;
import com.localprojecthub.config.AppPaths;
import com.localprojecthub.dao.AppSettingDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.model.enums.AIProviderType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * 系统设置服务（阶段七，阶段七任务 15）。
 *
 * <p>应用偏好存 app_settings；自动备份开关影响 {@link BackupService#checkAutoBackupOnStartup()} 是否执行；
 * API Key 只展示「是否已配置」状态，绝不返回明文（SRS FR-AI-017）。数据目录展示使用 AppPaths。</p>
 */
public class SettingsService {

    private static final Logger log = LoggerFactory.getLogger(SettingsService.class);

    public static final String KEY_AUTO_BACKUP_ENABLED = "settings.auto_backup_enabled";
    public static final String KEY_DEFAULT_PROJECT_VIEW = "default_project_view";

    private final AppSettingDao settingDao;
    private final ApiKeyStore keyStore;
    private final AIAssistantService aiAssistant;
    private final DatabaseManager db;

    public SettingsService(DatabaseManager db) {
        this(db, new AppSettingDao(db), new WindowsCredentialApiKeyStore());
    }

    public SettingsService(DatabaseManager db, AppSettingDao settingDao, ApiKeyStore keyStore) {
        this.db = db;
        this.settingDao = settingDao;
        this.keyStore = keyStore;
        this.aiAssistant = new AIAssistantService(db, settingDao, keyStore);
    }

    // ===== 应用偏好 =====

    public boolean isAutoBackupEnabled() {
        String v = settingDao.get(KEY_AUTO_BACKUP_ENABLED);
        return v == null || Boolean.parseBoolean(v); // 默认开启
    }

    public void setAutoBackupEnabled(boolean enabled) {
        settingDao.set(KEY_AUTO_BACKUP_ENABLED, Boolean.toString(enabled));
    }

    public String getDefaultProjectView() {
        String v = settingDao.get(KEY_DEFAULT_PROJECT_VIEW);
        return v == null || v.isBlank() ? "CARD" : v;
    }

    public void setDefaultProjectView(String view) {
        settingDao.set(KEY_DEFAULT_PROJECT_VIEW, view);
    }

    public AIProviderType getAiProvider() {
        return aiAssistant.getPreferredProvider();
    }

    public void setAiProvider(AIProviderType type) {
        aiAssistant.setPreferredProvider(type);
    }

    // ===== AI API Key 状态（仅状态，不明文） =====

    public boolean isApiKeyConfigured() {
        try {
            AIProviderConfig cfg = aiAssistant.loadConfig();
            return aiAssistant.hasApiKey(cfg.getProviderId());
        } catch (Exception e) {
            log.debug("检查 API Key 状态失败: {}", e.getMessage());
            return false;
        }
    }

    // ===== 数据目录展示 =====

    public Path dataDir() {
        return AppPaths.appDataDir();
    }

    public Path databaseFile() {
        return db.getDatabasePath() != null ? db.getDatabasePath() : AppPaths.databaseFile();
    }

    public Path backupsDir() {
        return AppPaths.backupsDir();
    }
}
