package com.localprojecthub.model;

/** 项目总结历史版本值对象，映射 project_summary_versions 表（数据库设计 4.14）。 */
public class ProjectSummaryVersion {

    private long id;
    private long summaryId;
    private long projectId;
    private int versionNo;
    private String content;
    private boolean aiGenerated;
    private String createdAt;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getSummaryId() { return summaryId; }
    public void setSummaryId(long summaryId) { this.summaryId = summaryId; }
    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
    public int getVersionNo() { return versionNo; }
    public void setVersionNo(int versionNo) { this.versionNo = versionNo; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public boolean isAiGenerated() { return aiGenerated; }
    public void setAiGenerated(boolean aiGenerated) { this.aiGenerated = aiGenerated; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
