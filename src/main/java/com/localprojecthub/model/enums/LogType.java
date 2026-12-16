package com.localprojecthub.model.enums;

/** 开发日志类型（数据库设计文档 4.8）。 */
public enum LogType {
    DAILY("日常开发"),
    PROBLEM("问题记录"),
    SOLUTION("解决方案"),
    PROGRESS("进度记录"),
    OTHER("其他");

    private final String displayName;

    LogType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static LogType from(String value) {
        return value == null ? null : LogType.valueOf(value);
    }
}
