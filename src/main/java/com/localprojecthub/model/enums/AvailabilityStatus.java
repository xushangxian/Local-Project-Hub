package com.localprojecthub.model.enums;

/**
 * 目录路径可用性状态（数据库设计文档 4.5）。
 *
 * <p>路径失效时只更新状态为 MISSING，不删除目录记录；
 * 系统不扫描磁盘、不猜测路径（设计文档 2.5）。</p>
 */
public enum AvailabilityStatus {
    AVAILABLE("可访问"),
    MISSING("路径失效"),
    UNKNOWN("尚未检查");

    private final String displayName;

    AvailabilityStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static AvailabilityStatus from(String value) {
        return value == null ? null : AvailabilityStatus.valueOf(value);
    }
}
