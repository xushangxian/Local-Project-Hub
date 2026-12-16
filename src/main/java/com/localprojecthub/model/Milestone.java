package com.localprojecthub.model;

import com.localprojecthub.model.enums.MilestoneStatus;

/**
 * 里程碑实体，映射 milestones 表（数据库设计文档 4.7）。
 *
 * <p>里程碑不参与自动进度公式；完成状态必须由用户手动确认，
 * 任务全部完成仅提示检查阶段成果，不自动完成里程碑。</p>
 */
public class Milestone extends BaseEntity {

    private long projectId;
    private String milestoneName;
    private String description;
    private String plannedDate;
    private String completedAt;
    private MilestoneStatus status = MilestoneStatus.PENDING;
    private int sortOrder = 0;
    private String createdAt;
    private String updatedAt;

    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
    public String getMilestoneName() { return milestoneName; }
    public void setMilestoneName(String milestoneName) { this.milestoneName = milestoneName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPlannedDate() { return plannedDate; }
    public void setPlannedDate(String plannedDate) { this.plannedDate = plannedDate; }
    public String getCompletedAt() { return completedAt; }
    public void setCompletedAt(String completedAt) { this.completedAt = completedAt; }
    public MilestoneStatus getStatus() { return status; }
    public void setStatus(MilestoneStatus status) { this.status = status; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
}
