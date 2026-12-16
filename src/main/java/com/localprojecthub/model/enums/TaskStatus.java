package com.localprojecthub.model.enums;

/** 任务状态：第一版固定四种（数据库设计文档 4.6）。CANCELLED 不参与自动进度计算。 */
public enum TaskStatus {
    TODO("待办"),
    IN_PROGRESS("进行中"),
    COMPLETED("已完成"),
    CANCELLED("已取消");

    private final String displayName;

    TaskStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    /** 是否为参与自动进度计算的有效任务（排除已取消）。 */
    public boolean countsForProgress() {
        return this != CANCELLED;
    }

    public static TaskStatus from(String value) {
        return value == null ? null : TaskStatus.valueOf(value);
    }
}
