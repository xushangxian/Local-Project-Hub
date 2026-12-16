package com.localprojecthub.model.enums;

/** 项目资料类型（数据库设计文档 4.13）。 */
public enum MaterialType {
    DOCUMENT("文档"),
    IMAGE("图片"),
    CODE("代码"),
    ARCHIVE("压缩包"),
    OTHER("其他");

    private final String displayName;

    MaterialType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static MaterialType from(String value) {
        return value == null ? null : MaterialType.valueOf(value);
    }
}
