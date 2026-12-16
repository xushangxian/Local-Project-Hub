package com.localprojecthub.model;

import com.localprojecthub.model.enums.VerificationStatus;

/**
 * AI 协作记录实体，映射 ai_collaborations 表（数据库设计 4.10、SRS FR-AI-001/002/005）。
 *
 * <p>记录手动粘贴或整理的 AI 对话：工具名、协作任务、原始需求、AI 输出、用户验证结果与状态。
 * verificationStatus 保护「AI 生成 ≠ 任务完成」：只有用户验证 PASSED 才可据此推进任务（FR-AI-004）。</p>
 */
public class AICollaboration extends BaseEntity {

    private long projectId;
    private Long taskId;
    private String toolName;
    private String taskDescription;
    private String originalContent;
    private String aiOutput;
    private String userVerification;
    private VerificationStatus verificationStatus;
    private String createdAt;
    private String updatedAt;

    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
    public Long getTaskId() { return taskId; }
    public void setTaskId(Long taskId) { this.taskId = taskId; }
    public String getToolName() { return toolName; }
    public void setToolName(String toolName) { this.toolName = toolName; }
    public String getTaskDescription() { return taskDescription; }
    public void setTaskDescription(String taskDescription) { this.taskDescription = taskDescription; }
    public String getOriginalContent() { return originalContent; }
    public void setOriginalContent(String originalContent) { this.originalContent = originalContent; }
    public String getAiOutput() { return aiOutput; }
    public void setAiOutput(String aiOutput) { this.aiOutput = aiOutput; }
    public String getUserVerification() { return userVerification; }
    public void setUserVerification(String userVerification) { this.userVerification = userVerification; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(VerificationStatus verificationStatus) { this.verificationStatus = verificationStatus; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
