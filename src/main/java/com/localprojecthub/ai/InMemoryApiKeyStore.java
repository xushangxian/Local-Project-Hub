package com.localprojecthub.ai;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版 API Key 存储：仅用于测试与无 Credential Manager 的降级场景。
 *
 * <p>进程结束即丢失，天然不落盘，符合「不进数据库/配置文件/备份」。生产环境由
 * WindowsCredentialApiKeyStore 替换。</p>
 */
public class InMemoryApiKeyStore implements ApiKeyStore {

    private final Map<String, String> keys = new ConcurrentHashMap<>();

    @Override
    public void save(String providerId, String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            keys.remove(providerId);
        } else {
            keys.put(providerId, apiKey);
        }
    }

    @Override
    public String load(String providerId) {
        return keys.get(providerId);
    }

    @Override
    public void delete(String providerId) {
        keys.remove(providerId);
    }

    @Override
    public boolean exists(String providerId) {
        String v = keys.get(providerId);
        return v != null && !v.isBlank();
    }
}
