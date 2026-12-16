package com.localprojecthub.ai;

import com.localprojecthub.model.enums.AIProviderType;

import java.util.ArrayList;
import java.util.List;

/**
 * 在线请求发送前的预览信息（阶段六任务 13、SRS FR-AI-006、EX-016）。
 *
 * <p>用户必须在看到「具体发送内容、目标服务商、相关文件信息」并确认后，才允许发送。
 * 无 API Key 时走手动粘贴模式，无需此确认。</p>
 */
public class AIRequestPreview {

    private AIProviderType providerType;
    private String providerName;
    private String promptContent;
    private final List<String> fileDescriptions = new ArrayList<>();
    private long totalFileBytes;

    public AIProviderType getProviderType() { return providerType; }
    public void setProviderType(AIProviderType providerType) { this.providerType = providerType; }
    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }
    public String getPromptContent() { return promptContent; }
    public void setPromptContent(String promptContent) { this.promptContent = promptContent; }
    public List<String> getFileDescriptions() { return fileDescriptions; }
    public long getTotalFileBytes() { return totalFileBytes; }
    public void setTotalFileBytes(long totalFileBytes) { this.totalFileBytes = totalFileBytes; }

    public void addFile(String description, long bytes) {
        fileDescriptions.add(description);
        totalFileBytes += bytes;
    }

    /** 汇总为一段可展示的文本。 */
    public String asText() {
        StringBuilder sb = new StringBuilder();
        sb.append("目标服务商：").append(providerName).append("\n\n");
        sb.append("【发送内容】\n").append(nvl(promptContent)).append("\n\n");
        sb.append("【附带文件】\n");
        if (fileDescriptions.isEmpty()) {
            sb.append("（无）");
        } else {
            for (String f : fileDescriptions) {
                sb.append("- ").append(f).append("\n");
            }
            sb.append("合计：").append(totalFileBytes).append(" 字节");
        }
        return sb.toString();
    }

    private String nvl(String s) { return s == null ? "" : s; }
}
