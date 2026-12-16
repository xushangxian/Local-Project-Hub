package com.localprojecthub.ai;

import com.localprojecthub.model.enums.AIProviderType;

import java.util.List;

/**
 * 本地规则 Provider：不联网、不需 API Key 的降级实现。
 *
 * <p>实际的结构化分析由各 Service 基于本地数据库数据完成（如进度分析、下一步任务推荐），
 * 本 Provider 仅提供统一的「原样回显提示词」实现，保证 AI 助手界面在无任何外部依赖时
 * 仍可工作。输出同样视为候选内容，需用户确认。</p>
 */
public class LocalRulesProvider implements AIProvider {

    @Override
    public AIProviderType type() {
        return AIProviderType.LOCAL_RULES;
    }

    @Override
    public String displayName() {
        return "本地规则分析";
    }

    @Override
    public boolean requiresApiKey() {
        return false;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String generate(String prompt, List<AIFileRef> files) {
        return prompt == null ? "" : prompt;
    }
}
