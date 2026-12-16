package com.localprojecthub.model;

import com.localprojecthub.model.enums.LogType;
import com.localprojecthub.model.enums.SourceType;

import java.util.List;

/**
 * 开发日志实体，映射 development_logs 表（数据库设计文档 4.8）。
 *
 * <p>采用逻辑删除并支持恢复；每次正式修改前保存旧版本到 development_log_versions，
 * 删除与恢复不清除历史版本。</p>
 */
public class DevelopmentLog extends BaseEntity {

    private long projectId;
    private String title;
    private String content;
    private LogType logType = LogType.DAILY;
    private SourceType sourceType = SourceType.MANUAL;
    private String recordedAt;
    private boolean deleted;
    private String deletedAt;
    private String createdAt;
    private String updatedAt;

    /** 非持久化字段：待关联的任务 id 列表，供 Service 在事务内编排日志-任务关联。 */
    private List<Long> pendingTaskIds;

    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public LogType getLogType() { return logType; }
    public void setLogType(LogType logType) { this.logType = logType; }
    public SourceType getSourceType() { return sourceType; }
    public void setSourceType(SourceType sourceType) { this.sourceType = sourceType; }
    public String getRecordedAt() { return recordedAt; }
    public void setRecordedAt(String recordedAt) { this.recordedAt = recordedAt; }
    public boolean isDeleted() { return deleted; }
    public void setDeleted(boolean deleted) { this.deleted = deleted; }
    public String getDeletedAt() { return deletedAt; }
    public void setDeletedAt(String deletedAt) { this.deletedAt = deletedAt; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
    public List<Long> getPendingTaskIds() { return pendingTaskIds; }
    public void setPendingTaskIds(List<Long> pendingTaskIds) { this.pendingTaskIds = pendingTaskIds; }
}
