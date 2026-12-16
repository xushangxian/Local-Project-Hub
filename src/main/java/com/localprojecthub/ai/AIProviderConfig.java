package com.localprojecthub.ai;

/**
 * AI 服务商配置（阶段六任务 3，SRS FR-AI-017）。
 *
 * <p>只保存非敏感配置：服务商标识、API 基址、模型名、超时。API Key 不在此对象中，
 * 由 {@link ApiKeyStore} 单独安全保存。配置存 app_settings（JSON），不存 API Key。</p>
 */
public class AIProviderConfig {

    private String providerId = "openai-compatible";
    private String displayName = "OpenAI 兼容 API";
    private String baseUrl = "https://api.openai.com/v1";
    private String model = "gpt-4o-mini";
    private int connectTimeoutSeconds = 10;
    private int requestTimeoutSeconds = 60;

    public String getProviderId() { return providerId; }
    public void setProviderId(String providerId) { this.providerId = providerId; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public int getConnectTimeoutSeconds() { return connectTimeoutSeconds; }
    public void setConnectTimeoutSeconds(int connectTimeoutSeconds) { this.connectTimeoutSeconds = connectTimeoutSeconds; }
    public int getRequestTimeoutSeconds() { return requestTimeoutSeconds; }
    public void setRequestTimeoutSeconds(int requestTimeoutSeconds) { this.requestTimeoutSeconds = requestTimeoutSeconds; }
}
