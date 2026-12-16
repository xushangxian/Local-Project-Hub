package com.localprojecthub.model;

import com.localprojecthub.model.enums.SummaryType;

/**
 * 项目总结实体，映射 project_summaries 表（数据库设计 4.14、SRS FR-SUM-001~004 / FR-AI-010/015）。
 *
 * <p>分阶段总结（STAGE）与最终总结（FINAL）；isAiGenerated 标记是否由 AI 生成。
 * AI 生成的总结必须经用户确认后才保存为正式版本（FR-SUM-004），因此 Service 对 AI 内容
 * 强制走「预览 → 确认 → 保存」流程，并在保存时写入历史版本。</p>
 */
public class ProjectSummary extends BaseEntity {

    private long projectId;
    private SummaryType summaryType;
    private String background;
    private String technologyStack;
    private String coreFeatures;
    private String developmentProcess;
    private String problemsSolutions;
    private String finalResult;
    private String personalReflection;
    private String content;
    private boolean aiGenerated;
    private String createdAt;
    private String updatedAt;

    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
    public SummaryType getSummaryType() { return summaryType; }
    public void setSummaryType(SummaryType summaryType) { this.summaryType = summaryType; }
    public String getBackground() { return background; }
    public void setBackground(String background) { this.background = background; }
    public String getTechnologyStack() { return technologyStack; }
    public void setTechnologyStack(String technologyStack) { this.technologyStack = technologyStack; }
    public String getCoreFeatures() { return coreFeatures; }
    public void setCoreFeatures(String coreFeatures) { this.coreFeatures = coreFeatures; }
    public String getDevelopmentProcess() { return developmentProcess; }
    public void setDevelopmentProcess(String developmentProcess) { this.developmentProcess = developmentProcess; }
    public String getProblemsSolutions() { return problemsSolutions; }
    public void setProblemsSolutions(String problemsSolutions) { this.problemsSolutions = problemsSolutions; }
    public String getFinalResult() { return finalResult; }
    public void setFinalResult(String finalResult) { this.finalResult = finalResult; }
    public String getPersonalReflection() { return personalReflection; }
    public void setPersonalReflection(String personalReflection) { this.personalReflection = personalReflection; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public boolean isAiGenerated() { return aiGenerated; }
    public void setAiGenerated(boolean aiGenerated) { this.aiGenerated = aiGenerated; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
