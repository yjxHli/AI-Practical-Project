package com.xjy.ai.model;

/**
 * 已生效的模型运行时配置（解密后的 Key 仅驻留内存）。
 * accessType=API 时按 OpenAI 兼容 /chat/completions 调用；LOCAL 时按本地 {prompt} 契约调用。
 * Implements: plan.md#3.2 /internal/ai/model-config/apply；spec.md#AC-92。
 */
public record AppliedModelConfig(Long modelId, String baseUrl, String apiKey,
                                 String modelName, String accessType) {
}
