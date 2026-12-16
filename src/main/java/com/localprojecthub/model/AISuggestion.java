package com.localprojecthub.model;

import com.localprojecthub.model.enums.SuggestionStatus;
import com.localprojecthub.model.enums.SuggestionType;

/**
 * AI 分析建议实体，映射 ai_suggestions 表（数据库设计 4.11、SRS FR-AI-006/016）。
 *
 * <p>AI 的一切产出默认落在这里作为「候选内容」，状态三态：PENDING / ACCEPTED / IGNORED。
 * 即使被接受，创建正式任务/修改正式业务数据仍需用户再次明确确认（FR-AI-016）。
 * relatedTaskId 在用户确认后将建议转为正式任务时回填，建立建议与正式任务的关联。</p>
 */
public class AISuggestion extends BaseEntity {

    private long projectId;
    private SuggestionType suggestionType;
    private String title;
    private String content;
    private Long relatedTaskId;
    private SuggestionStatus status;
    private String createdAt;
    private String processedAt;

    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
    public SuggestionType getSuggestionType() { return suggestionType; }
    public void setSuggestionType(SuggestionType suggestionType) { this.suggestionType = suggestionType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public Long getRelatedTaskId() { return relatedTaskId; }
    public void setRelatedTaskId(Long relatedTaskId) { this.relatedTaskId = relatedTaskId; }
    public SuggestionStatus getStatus() { return status; }
    public void setStatus(SuggestionStatus status) { this.status = status; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getProcessedAt() { return processedAt; }
    public void setProcessedAt(String processedAt) { this.processedAt = processedAt; }
}
