package com.localprojecthub.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.localprojecthub.exception.AIException;
import com.localprojecthub.model.enums.AIProviderType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 在线 AI Provider（阶段六任务 2，SRS FR-AI-017）。
 *
 * <p>采用 OpenAI 兼容的 chat/completions 协议，便于适配不同服务商（改 baseUrl/model 即可）。
 * 设置连接超时与请求超时；失败抛 {@link AIException} 给出明确提示且不自动重试
 * （避免产生额外费用，SRS 609）。API Key 通过 {@link ApiKeyStore} 读取，仅在请求时注入 Header，
 * 不写入数据库/配置/日志。</p>
 */
public class OnlineApiProvider implements AIProvider {

    private static final Logger log = LoggerFactory.getLogger(OnlineApiProvider.class);
    private final ObjectMapper mapper = new ObjectMapper();

    private final AIProviderConfig config;
    private final ApiKeyStore keyStore;

    public OnlineApiProvider(AIProviderConfig config, ApiKeyStore keyStore) {
        this.config = config;
        this.keyStore = keyStore;
    }

    @Override
    public AIProviderType type() {
        return AIProviderType.ONLINE_API;
    }

    @Override
    public String displayName() {
        return config.getDisplayName();
    }

    @Override
    public boolean requiresApiKey() {
        return true;
    }

    @Override
    public boolean isAvailable() {
        try {
            String key = keyStore.load(config.getProviderId());
            return key != null && !key.isBlank();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public String generate(String prompt, List<AIFileRef> files) throws AIException {
        String apiKey;
        try {
            apiKey = keyStore.load(config.getProviderId());
        } catch (Exception e) {
            throw new AIException("读取 API Key 失败: " + e.getMessage(), e);
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new AIException("未配置 API Key，无法使用在线 API；请改用手动粘贴模式");
        }

        String fullPrompt = buildPrompt(prompt, files);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.getModel());
        List<Map<String, String>> messages = new ArrayList<>();
        Map<String, String> userMsg = new LinkedHashMap<>();
        userMsg.put("role", "user");
        userMsg.put("content", fullPrompt);
        messages.add(userMsg);
        body.put("messages", messages);
        body.put("temperature", 0.2);

        String url = trimTrailingSlash(config.getBaseUrl()) + "/chat/completions";
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(config.getConnectTimeoutSeconds()))
                    .build();
            String json = mapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(config.getRequestTimeoutSeconds()))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String msg = parseErrorMessage(response.body());
                throw new AIException("AI 服务返回错误 (" + response.statusCode() + "): " + msg);
            }
            JsonNode root = mapper.readTree(response.body());
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                throw new AIException("AI 响应格式异常：缺少 choices");
            }
            String content = choices.get(0).path("message").path("content").asText(null);
            if (content == null || content.isBlank()) {
                throw new AIException("AI 响应内容为空");
            }
            return content;
        } catch (AIException e) {
            throw e;
        } catch (java.net.ConnectException e) {
            throw new AIException("无法连接 AI 服务，请检查网络或 baseUrl 配置", e);
        } catch (java.net.http.HttpTimeoutException e) {
            throw new AIException("AI 服务请求超时，请稍后重试", e);
        } catch (java.io.IOException e) {
            throw new AIException("AI 网络请求失败: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AIException("AI 请求被中断", e);
        } catch (Exception e) {
            throw new AIException("AI 请求处理失败: " + e.getMessage(), e);
        }
    }

    private String buildPrompt(String prompt, List<AIFileRef> files) {
        StringBuilder sb = new StringBuilder(nvl(prompt));
        if (files != null && !files.isEmpty()) {
            for (AIFileRef f : files) {
                if (f == null) continue;
                sb.append("\n\n【附件：").append(f.getFileName()).append("】\n");
                sb.append(f.getContent() == null ? "(无法提取文本内容)" : f.getContent());
            }
        }
        return sb.toString();
    }

    private String parseErrorMessage(String body) {
        try {
            JsonNode root = mapper.readTree(body);
            JsonNode err = root.path("error");
            if (err.isObject() && err.has("message")) {
                return err.get("message").asText();
            }
        } catch (Exception ignored) {
            log.debug("解析 AI 错误响应失败，使用原始响应文本");
        }
        return body == null || body.length() > 200 ? "(无有效错误信息)" : body;
    }

    private String trimTrailingSlash(String s) {
        return s != null && s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    private String nvl(String s) { return s == null ? "" : s; }
}
