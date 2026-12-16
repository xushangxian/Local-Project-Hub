package com.localprojecthub.model.enums;

/** 项目状态：第一版固定四种，不支持自定义（数据库设计文档 4.3）。 */
public enum ProjectStatus {
    NOT_STARTED("未开始"),
    IN_PROGRESS("进行中"),
    COMPLETED("已完成"),
    PAUSED("已暂停");

    private final String displayName;

    ProjectStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static ProjectStatus from(String value) {
        return value == null ? null : ProjectStatus.valueOf(value);
    }
}
