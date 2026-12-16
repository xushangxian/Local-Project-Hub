package com.localprojecthub.model.enums;

/** 通知类型（数据库设计文档 4.15）。 */
public enum NotificationType {
    DEADLINE("项目临近截止"),
    INACTIVE("项目长期未更新"),
    AI_PENDING("AI 建议待处理"),
    TASK_OVERDUE("任务逾期");

    private final String displayName;

    NotificationType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static NotificationType from(String value) {
        return value == null ? null : NotificationType.valueOf(value);
    }
}
