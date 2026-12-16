package com.localprojecthub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.localprojecthub.ai.AIFileRef;
import com.localprojecthub.ai.AIProvider;
import com.localprojecthub.ai.AIProviderConfig;
import com.localprojecthub.ai.AIRequestPreview;
import com.localprojecthub.ai.ApiKeyStore;
import com.localprojecthub.ai.LocalRulesProvider;
import com.localprojecthub.ai.ManualPasteProvider;
import com.localprojecthub.ai.OnlineApiProvider;
import com.localprojecthub.ai.WindowsCredentialApiKeyStore;
import com.localprojecthub.dao.AppSettingDao;
import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AIException;
import com.localprojecthub.model.enums.AIProviderType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * AI 助手统一服务（阶段六门面）。
 *
 * <p>职责：管理 Provider（手动粘贴 / 本地规则 / 在线 API）、持久化非敏感配置、构造发送前预览、
 * 执行生成并返回「候选内容」（绝不直接写正式数据）。API Key 由 {@link ApiKeyStore} 管理，
 * 不进数据库/配置/日志。在线请求失败抛明确异常且不自动重试。</p>
 */
public class AIAssistantService extends BaseService {

    private static final Logger log = LoggerFactory.getLogger(AIAssistantService.class);
    private static final String KEY_PROVIDER_CONFIG = "ai.provider.config";
    private static final String KEY_PREFERRED_PROVIDER = "ai.preferred_provider";
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024; // 10MB

    private final ObjectMapper mapper = new ObjectMapper();
    private final AppSettingDao settingDao;
    private final ApiKeyStore keyStore;

    public AIAssistantService(DatabaseManager db) {
        this(db, new AppSettingDao(db), new WindowsCredentialApiKeyStore());
    }

    /** 可注入 ApiKeyStore 便于测试（内存实现）与不同平台。 */
    public AIAssistantService(DatabaseManager db, AppSettingDao settingDao, ApiKeyStore keyStore) {
        super(db);
        this.settingDao = settingDao;
        this.keyStore = keyStore;
    }

    // ===== 配置（非敏感，存 app_settings JSON） =====

    public AIProviderConfig loadConfig() {
        String json = settingDao.get(KEY_PROVIDER_CONFIG);
        if (json == null || json.isBlank()) {
            return new AIProviderConfig();
        }
        try {
            return mapper.readValue(json, AIProviderConfig.class);
        } catch (Exception e) {
            log.warn("读取 AI 配置失败，使用默认配置: {}", e.getMessage());
            return new AIProviderConfig();
        }
    }

    public void saveConfig(AIProviderConfig config) {
        if (config == null) {
            throw new AIException("AI 配置为空");
        }
        try {
            settingDao.set(KEY_PROVIDER_CONFIG, mapper.writeValueAsString(config));
        } catch (Exception e) {
            throw new AIException("保存 AI 配置失败: " + e.getMessage(), e);
        }
    }

    public AIProviderType getPreferredProvider() {
        String v = settingDao.get(KEY_PREFERRED_PROVIDER);
        if (v == null || v.isBlank()) {
            return AIProviderType.MANUAL_PASTE;
        }
        try {
            return AIProviderType.valueOf(v);
        } catch (Exception e) {
            return AIProviderType.MANUAL_PASTE;
        }
    }

    public void setPreferredProvider(AIProviderType type) {
        settingDao.set(KEY_PREFERRED_PROVIDER, type.name());
    }

    // ===== API Key（安全存储，绝不入库） =====

    public void saveApiKey(String providerId, String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new AIException("API Key 不能为空");
        }
        keyStore.save(providerId, apiKey.trim());
    }

    public boolean hasApiKey(String providerId) {
        return keyStore.exists(providerId);
    }

    public void deleteApiKey(String providerId) {
        keyStore.delete(providerId);
    }

    // ===== Provider 与预览 =====

    /** 获取指定类型的 Provider 实例。 */
    public AIProvider provider(AIProviderType type) {
        return switch (type) {
            case MANUAL_PASTE -> new ManualPasteProvider();
            case LOCAL_RULES -> new LocalRulesProvider();
            case ONLINE_API -> new OnlineApiProvider(loadConfig(), keyStore);
        };
    }

    /** 当前首选 Provider 是否可用（在线 API 需已配置 API Key）。 */
    public boolean isCurrentProviderAvailable() {
        return provider(getPreferredProvider()).isAvailable();
    }

    /** 构造在线请求发送前的预览信息（内容 + 服务商 + 文件信息）。 */
    public AIRequestPreview buildPreview(String prompt, List<AIFileRef> files) {
        AIProviderType type = getPreferredProvider();
        AIProvider p = provider(type);
        AIRequestPreview preview = new AIRequestPreview();
        preview.setProviderType(type);
        preview.setProviderName(p.displayName());
        preview.setPromptContent(prompt);
        if (files != null) {
            for (AIFileRef f : files) {
                if (f != null) {
                    preview.addFile(f.describe(), f.getSizeBytes());
                }
            }
        }
        return preview;
    }

    /**
     * 执行生成，返回候选内容（供 UI 预览/编辑/确认）。
     *
     * <p>在线 API 需要调用方先展示 preview 并获得用户确认后才会真正发送（由 UI 层把关）；
     * 本方法只负责调用 Provider。手动粘贴与本地规则无需确认即可返回候选。</p>
     */
    public String generate(String prompt, List<AIFileRef> files) {
        AIProvider p = provider(getPreferredProvider());
        if (!p.isAvailable()) {
            throw new AIException("当前 AI 方式不可用："
                    + (p.requiresApiKey() ? "未配置 API Key，请改用手动粘贴模式" : "请检查配置"));
        }
        return p.generate(prompt, files);
    }

    /**
     * 读取用户主动选择的单个资料文件（TXT/MD/PDF/DOCX，≤10MB）。
     *
     * <p>不遍历目录、不扫描磁盘。PDF/DOCX 第一版仅做有限文本提取；无法解析/为空时抛明确提示。
     * 这里只实现 TXT/MD 的可靠读取，PDF/DOCX 返回空内容并在描述中标注（由 UI 明确提示用户）。</p>
     */
    public AIFileRef readSelectedFile(String path) {
        if (path == null || path.isBlank()) {
            throw new AIException("未选择文件");
        }
        Path p;
        try {
            p = Paths.get(path);
        } catch (Exception e) {
            throw new AIException("文件路径无效: " + path, e);
        }
        if (!Files.exists(p) || !Files.isRegularFile(p)) {
            throw new AIException("文件不存在或不是普通文件: " + path);
        }
        String name = p.getFileName().toString();
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        if (!ext.equals("txt") && !ext.equals("md") && !ext.equals("pdf") && !ext.equals("docx")) {
            throw new AIException("不支持的文件类型: ." + ext + "（仅支持 TXT/MD/PDF/DOCX）");
        }
        long size;
        try {
            size = Files.size(p);
        } catch (Exception e) {
            throw new AIException("读取文件大小失败: " + e.getMessage(), e);
        }
        if (size > MAX_FILE_BYTES) {
            throw new AIException("文件超过 10MB 上限（" + size + " 字节），请拆分后再试");
        }
        String content = "";
        if (ext.equals("txt") || ext.equals("md")) {
            try {
                content = Files.readString(p);
            } catch (Exception e) {
                throw new AIException("读取文件内容失败: " + e.getMessage(), e);
            }
        } else {
            content = ""; // PDF/DOCX 第一版不内置解析，UI 明确提示
        }
        return new AIFileRef(path, name, ext, size, content);
    }
}
