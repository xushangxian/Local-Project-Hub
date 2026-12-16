package com.localprojecthub.model.enums;

/** AI 协作用户验证状态（数据库设计 4.10，与 CHECK 约束一致）。 */
public enum VerificationStatus {
    PENDING("待验证"),
    PASSED("已验证通过"),
    FAILED("验证未通过");

    private final String displayName;

    VerificationStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static VerificationStatus from(String value) {
        return value == null ? null : VerificationStatus.valueOf(value);
    }
}
