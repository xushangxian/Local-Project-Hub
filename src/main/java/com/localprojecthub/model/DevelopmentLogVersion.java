package com.localprojecthub.model;

import com.localprojecthub.model.enums.LogType;
import com.localprojecthub.model.enums.SourceType;

/**
 * 开发日志历史版本，映射 development_log_versions 表（数据库设计文档 4.19）。
 *
 * <p>保存日志每次正式修改前的旧内容；version_no 在同一日志内递增；
 * 删除与恢复日志不清除历史版本。</p>
 */
public class DevelopmentLogVersion extends BaseEntity {

    private long logId;
    private String title;
    private String content;
    private LogType logType;
    private SourceType sourceType;
    private String recordedAt;
    private int versionNo;
    private String createdAt;

    public long getLogId() { return logId; }
    public void setLogId(long logId) { this.logId = logId; }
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
    public int getVersionNo() { return versionNo; }
    public void setVersionNo(int versionNo) { this.versionNo = versionNo; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
