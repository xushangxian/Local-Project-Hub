package com.localprojecthub.model.enums;

/** AI 建议三态（数据库设计 4.11、SRS FR-AI-006）：待处理 / 已接受 / 已忽略。 */
public enum SuggestionStatus {
    PENDING("待处理"),
    ACCEPTED("已接受"),
    IGNORED("已忽略");

    private final String displayName;

    SuggestionStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static SuggestionStatus from(String value) {
        return value == null ? null : SuggestionStatus.valueOf(value);
    }
}
