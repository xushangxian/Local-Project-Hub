package com.localprojecthub.model.enums;

/** 记录来源（数据库设计文档 4.8）。 */
public enum SourceType {
    MANUAL("手动录入"),
    AI_ASSISTED("AI 辅助整理");

    private final String displayName;

    SourceType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static SourceType from(String value) {
        return value == null ? null : SourceType.valueOf(value);
    }
}
