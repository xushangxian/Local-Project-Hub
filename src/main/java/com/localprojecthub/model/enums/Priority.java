package com.localprojecthub.model.enums;

/** 任务优先级（数据库设计文档 4.6）。 */
public enum Priority {
    LOW("低"),
    MEDIUM("中"),
    HIGH("高"),
    URGENT("紧急");

    private final String displayName;

    Priority(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static Priority from(String value) {
        return value == null ? null : Priority.valueOf(value);
    }
}
