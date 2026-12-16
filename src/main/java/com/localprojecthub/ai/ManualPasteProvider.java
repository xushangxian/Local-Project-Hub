package com.localprojecthub.ai;

import com.localprojecthub.model.enums.AIProviderType;

import java.util.List;

/**
 * 手动粘贴 Provider（阶段六任务 5、SRS FR-AI-001，P0）。
 *
 * <p>用户直接粘贴 AI 对话内容或摘要，系统原样返回作为候选内容，交由后续「整理为结构化内容 /
 * 预览 / 用户确认」流程。恒可用，不需要 API Key，不发起任何网络请求（验收 2）。</p>
 */
public class ManualPasteProvider implements AIProvider {

    @Override
    public AIProviderType type() {
        return AIProviderType.MANUAL_PASTE;
    }

    @Override
    public String displayName() {
        return "手动粘贴";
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
        if (prompt == null || prompt.isBlank()) {
            return "";
        }
        // 手动粘贴模式：内容即用户粘贴内容，原样作为候选；附带文件内容仅作参考附加展示。
        StringBuilder sb = new StringBuilder(prompt);
        if (files != null && !files.isEmpty()) {
            for (AIFileRef f : files) {
                if (f != null && f.getContent() != null && !f.getContent().isBlank()) {
                    sb.append("\n\n【附件：").append(f.getFileName()).append("】\n").append(f.getContent());
                }
            }
        }
        return sb.toString();
    }
}
