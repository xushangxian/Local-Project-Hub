package com.localprojecthub.model.enums;

/** 目录用途标签（数据库设计文档 4.5）。 */
public enum UsageType {
    SOURCE_CODE("源代码"),
    DOCUMENT("项目文档"),
    SCREENSHOT("截图资料"),
    OTHER("其他");

    private final String displayName;

    UsageType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static UsageType from(String value) {
        return value == null ? null : UsageType.valueOf(value);
    }
}
