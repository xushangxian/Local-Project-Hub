package com.localprojecthub.ai;

import com.localprojecthub.exception.AIException;
import com.localprojecthub.model.enums.AIProviderType;

import java.util.List;

/**
 * 统一 AI Provider 接口（阶段六任务 1）。
 *
 * <p>所有在线服务商与手动粘贴模式都实现此接口，Service 层只依赖接口，便于扩展不同服务商
 * （FR-AI-017「为未来扩展不同 AI 服务商保留接口」）。实现的 generate 只返回「候选文本」，
 * 绝不直接写正式数据——预览、编辑、确认由 Service/UI 负责。</p>
 */
public interface AIProvider {

    /** Provider 类型。 */
    AIProviderType type();

    /** 展示名称（用于发送前展示目标服务商）。 */
    String displayName();

    /** 是否需要 API Key（在线 API 为 true，手动粘贴为 false）。 */
    boolean requiresApiKey();

    /** 当前是否可用（手动粘贴恒可用；在线 API 需已配置 API Key）。 */
    boolean isAvailable();

    /**
     * 生成候选内容。
     *
     * @param prompt 发送给 AI 的提示词/粘贴内容
     * @param files  用户主动选择的文件（单个优先），可为空列表
     * @return AI 输出的候选文本（未经确认，不可直接作为正式数据）
     * @throws AIException 网络异常、超时、鉴权失败、解析失败等（手动模式不抛）
     */
    String generate(String prompt, List<AIFileRef> files) throws AIException;
}
