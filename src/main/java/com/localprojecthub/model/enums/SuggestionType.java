package com.localprojecthub.model.enums;

/** AI 建议类型（数据库设计 4.11，与 CHECK 约束一致）。 */
public enum SuggestionType {
    NEXT_TASK("下一步任务"),
    PROGRESS_ANALYSIS("进度分析"),
    RISK("风险提示"),
    TECHNICAL("技术建议"),
    SUMMARY("总结建议"),
    OTHER("其他");

    private final String displayName;

    SuggestionType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static SuggestionType from(String value) {
        return value == null ? null : SuggestionType.valueOf(value);
    }
}
