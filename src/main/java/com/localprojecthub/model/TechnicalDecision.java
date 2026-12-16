package com.localprojecthub.model;

/**
 * 技术决策实体，映射 technical_decisions 表（数据库设计文档 4.12）。
 *
 * <p>记录背景、问题、候选方案、优缺点对比、最终选择与决策理由；
 * related_ai_id 允许为空，指向 ai_collaborations（阶段六 AI 模块落地后使用）。</p>
 */
public class TechnicalDecision extends BaseEntity {

    private long projectId;
    private String title;
    private String background;
    private String problemDescription;
    private String candidateSolutions;
    private String advantages;
    private String disadvantages;
    private String finalDecision;
    private String decisionReason;
    private Long relatedAiId;
    private String createdAt;
    private String updatedAt;

    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBackground() { return background; }
    public void setBackground(String background) { this.background = background; }
    public String getProblemDescription() { return problemDescription; }
    public void setProblemDescription(String problemDescription) { this.problemDescription = problemDescription; }
    public String getCandidateSolutions() { return candidateSolutions; }
    public void setCandidateSolutions(String candidateSolutions) { this.candidateSolutions = candidateSolutions; }
    public String getAdvantages() { return advantages; }
    public void setAdvantages(String advantages) { this.advantages = advantages; }
    public String getDisadvantages() { return disadvantages; }
    public void setDisadvantages(String disadvantages) { this.disadvantages = disadvantages; }
    public String getFinalDecision() { return finalDecision; }
    public void setFinalDecision(String finalDecision) { this.finalDecision = finalDecision; }
    public String getDecisionReason() { return decisionReason; }
    public void setDecisionReason(String decisionReason) { this.decisionReason = decisionReason; }
    public Long getRelatedAiId() { return relatedAiId; }
    public void setRelatedAiId(Long relatedAiId) { this.relatedAiId = relatedAiId; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
