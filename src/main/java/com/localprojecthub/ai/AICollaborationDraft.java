package com.localprojecthub.ai;

/**
 * AI 协作整理草稿（SRS FR-AI-002/003）。
 *
 * <p>把粘贴的 AI 对话整理为结构化字段，作为「预览 + 可编辑 + 用户确认」的载体。
 * 草稿本身不是正式数据，只有用户确认后才由 Service 写入正式记录。</p>
 */
public class AICollaborationDraft {

    private String toolName;
    private String taskDescription;
    private String originalContent;
    private String aiOutput;
    private String developmentSummary;
    private String userVerification;

    public String getToolName() { return toolName; }
    public void setToolName(String toolName) { this.toolName = toolName; }
    public String getTaskDescription() { return taskDescription; }
    public void setTaskDescription(String taskDescription) { this.taskDescription = taskDescription; }
    public String getOriginalContent() { return originalContent; }
    public void setOriginalContent(String originalContent) { this.originalContent = originalContent; }
    public String getAiOutput() { return aiOutput; }
    public void setAiOutput(String aiOutput) { this.aiOutput = aiOutput; }
    public String getDevelopmentSummary() { return developmentSummary; }
    public void setDevelopmentSummary(String developmentSummary) { this.developmentSummary = developmentSummary; }
    public String getUserVerification() { return userVerification; }
    public void setUserVerification(String userVerification) { this.userVerification = userVerification; }

    /** 结构化预览文本。 */
    public String asText() {
        StringBuilder sb = new StringBuilder();
        line(sb, "AI 工具", toolName);
        line(sb, "协作任务", taskDescription);
        line(sb, "原始需求", originalContent);
        line(sb, "AI 完成内容", aiOutput);
        line(sb, "开发过程摘要", developmentSummary);
        return sb.toString();
    }

    private void line(StringBuilder sb, String label, String v) {
        sb.append("【").append(label).append("】\n")
                .append(v == null ? "" : v).append("\n\n");
    }
}
