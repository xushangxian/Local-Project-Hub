package com.localprojecthub.model.enums;

/**
 * AI Provider 类型（阶段六统一接口）。
 *
 * <p>MANUAL_PASTE：手动粘贴 AI 对话/摘要，P0，无 API Key 独立可用；
 * ONLINE_API：在线服务商接入，P1，需 API Key，发送前须用户确认。
 * 本地规则实现（LOCAL_RULES）不依赖任何服务商，用于生成结构化建议草案。</p>
 */
public enum AIProviderType {
    MANUAL_PASTE("手动粘贴"),
    ONLINE_API("在线 API"),
    LOCAL_RULES("本地规则");

    private final String displayName;

    AIProviderType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
