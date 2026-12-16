package com.localprojecthub.model.enums;

/** 项目总结类型（数据库设计 4.14，与 CHECK 约束一致）。 */
public enum SummaryType {
    STAGE("阶段总结"),
    FINAL("最终总结");

    private final String displayName;

    SummaryType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static SummaryType from(String value) {
        return value == null ? null : SummaryType.valueOf(value);
    }
}
