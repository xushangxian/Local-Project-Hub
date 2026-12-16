package com.localprojecthub.ai;

/**
 * API Key 安全存储接口（阶段六任务 4、SRS FR-AI-017）。
 *
 * <p>API Key 由 Windows Credential Manager 保存，不进入数据库、普通配置文件与备份。
 * 通过接口注入，便于测试用内存实现替换，生产用 Windows Credential Manager 实现。</p>
 */
public interface ApiKeyStore {

    /** 保存指定服务商的 API Key。 */
    void save(String providerId, String apiKey);

    /** 读取指定服务商的 API Key；不存在返回 null。 */
    String load(String providerId);

    /** 删除指定服务商的 API Key。 */
    void delete(String providerId);

    /** 指定服务商是否已配置 API Key。 */
    boolean exists(String providerId);
}
