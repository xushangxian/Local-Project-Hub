package com.localprojecthub.model.enums;

/** 进度模式：AUTO 由任务自动计算，MANUAL 由用户手动设置（数据库设计文档 4.3）。 */
public enum ProgressMode {
    AUTO("自动计算"),
    MANUAL("手动设置");

    private final String displayName;

    ProgressMode(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static ProgressMode from(String value) {
        return value == null ? null : ProgressMode.valueOf(value);
    }
}
