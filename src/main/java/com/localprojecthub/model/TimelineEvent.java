package com.localprojecthub.model;

/**
 * 时间线事件值对象（数据库设计文档 7.3、SRS FR-LOG-004）。
 *
 * <p>时间线不建独立表，查询时由各业务记录派生聚合：项目创建、状态变化、
 * 任务完成、里程碑完成、开发日志、技术决策、AI 协作、项目总结。本类只承载
 * 展示所需字段，并可携带来源类型与来源 id 以便跳转详情。</p>
 */
public class TimelineEvent {

    /** 事件来源类型：用于图标/跳转。 */
    public enum Source {
        PROJECT_CREATED("项目创建"),
        PROJECT_STATUS("状态变化"),
        TASK_COMPLETED("任务完成"),
        MILESTONE_COMPLETED("阶段完成"),
        DEV_LOG("开发日志"),
        TECH_DECISION("技术决策"),
        AI_COLLABORATION("AI 协作"),
        PROJECT_SUMMARY("项目总结");

        private final String displayName;

        Source(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    private Source source;
    private String eventTime;   // ISO 8601，用于排序
    private String title;
    private String detail;
    private long sourceId;      // 对应业务记录 id，便于跳转
    private long projectId;

    public TimelineEvent() {
    }

    public TimelineEvent(Source source, String eventTime, String title, String detail, long sourceId, long projectId) {
        this.source = source;
        this.eventTime = eventTime;
        this.title = title;
        this.detail = detail;
        this.sourceId = sourceId;
        this.projectId = projectId;
    }

    public Source getSource() { return source; }
    public void setSource(Source source) { this.source = source; }
    public String getEventTime() { return eventTime; }
    public void setEventTime(String eventTime) { this.eventTime = eventTime; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
    public long getSourceId() { return sourceId; }
    public void setSourceId(long sourceId) { this.sourceId = sourceId; }
    public long getProjectId() { return projectId; }
    public void setProjectId(long projectId) { this.projectId = projectId; }
}
