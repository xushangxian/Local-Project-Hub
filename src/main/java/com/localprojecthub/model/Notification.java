package com.localprojecthub.model;

import com.localprojecthub.model.enums.NotificationType;

/**
 * 应用内通知实体，映射 notifications 表（数据库设计文档 4.15）。
 *
 * <p>第一版仅应用内通知，不实现桌面推送。dedup_key = 对象 + 规则，
 * 同一对象同一规则在条件持续期间去重，条件解除后允许再次产生新通知。</p>
 */
public class Notification extends BaseEntity {

    private Long projectId;
    private Long taskId;
    private NotificationType notificationType;
    private String title;
    private String content;
    private boolean read;
    private String dedupKey;
    private String createdAt;
    private String readAt;

    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
    public Long getTaskId() { return taskId; }
    public void setTaskId(Long taskId) { this.taskId = taskId; }
    public NotificationType getNotificationType() { return notificationType; }
    public void setNotificationType(NotificationType notificationType) { this.notificationType = notificationType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }
    public String getDedupKey() { return dedupKey; }
    public void setDedupKey(String dedupKey) { this.dedupKey = dedupKey; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getReadAt() { return readAt; }
    public void setReadAt(String readAt) { this.readAt = readAt; }
}
