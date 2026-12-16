package com.localprojecthub.model.enums;

/** 里程碑状态（数据库设计文档 4.7）。完成必须由用户手动确认。 */
public enum MilestoneStatus {
    PENDING("未开始"),
    IN_PROGRESS("进行中"),
    COMPLETED("已完成"),
    CANCELLED("已取消");

    private final String displayName;

    MilestoneStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static MilestoneStatus from(String value) {
        return value == null ? null : MilestoneStatus.valueOf(value);
    }
}
