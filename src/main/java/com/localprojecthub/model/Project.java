package com.localprojecthub.model;

import com.localprojecthub.model.enums.ProgressMode;
import com.localprojecthub.model.enums.ProjectStatus;

/**
 * 项目实体，映射 projects 表（数据库设计文档 4.3）。
 *
 * <p>作为分层架构的首个落地实体，用于验证 DAO/Service 基础设施的正确性。</p>
 */
public class Project extends BaseEntity {

    private String projectName;
    private String description;
    private Long projectTypeId;
    private ProjectStatus status = ProjectStatus.NOT_STARTED;
    private ProgressMode progressMode = ProgressMode.AUTO;
    private double autoProgress = 0.0;
    private double manualProgress = 0.0;
    private String startDate;
    private String expectedEndDate;
    private String actualEndDate;
    private Long mainDirectoryId;
    private int sortOrder = 0;
    private String createdAt;
    private String updatedAt;
    private boolean deleted = false;
    private String deletedAt;

    public String getProjectName() {
        return projectName;
    }

    public void setProjectName(String projectName) {
        this.projectName = projectName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Long getProjectTypeId() {
        return projectTypeId;
    }

    public void setProjectTypeId(Long projectTypeId) {
        this.projectTypeId = projectTypeId;
    }

    public ProjectStatus getStatus() {
        return status;
    }

    public void setStatus(ProjectStatus status) {
        this.status = status;
    }

    public ProgressMode getProgressMode() {
        return progressMode;
    }

    public void setProgressMode(ProgressMode progressMode) {
        this.progressMode = progressMode;
    }

    public double getAutoProgress() {
        return autoProgress;
    }

    public void setAutoProgress(double autoProgress) {
        this.autoProgress = autoProgress;
    }

    public double getManualProgress() {
        return manualProgress;
    }

    public void setManualProgress(double manualProgress) {
        this.manualProgress = manualProgress;
    }

    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        this.startDate = startDate;
    }

    public String getExpectedEndDate() {
        return expectedEndDate;
    }

    public void setExpectedEndDate(String expectedEndDate) {
        this.expectedEndDate = expectedEndDate;
    }

    public String getActualEndDate() {
        return actualEndDate;
    }

    public void setActualEndDate(String actualEndDate) {
        this.actualEndDate = actualEndDate;
    }

    public Long getMainDirectoryId() {
        return mainDirectoryId;
    }

    public void setMainDirectoryId(Long mainDirectoryId) {
        this.mainDirectoryId = mainDirectoryId;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    public String getDeletedAt() {
        return deletedAt;
    }

    public void setDeletedAt(String deletedAt) {
        this.deletedAt = deletedAt;
    }

    /**
     * 当前展示进度：AUTO 模式取自动进度，MANUAL 模式取手动进度。
     * 内部保存精确值，界面展示时由调用方四舍五入为整数。
     */
    public double getDisplayProgress() {
        return progressMode == ProgressMode.MANUAL ? manualProgress : autoProgress;
    }
}
