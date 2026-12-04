package com.xjy.ai.model;

import java.util.Map;

/**
 * 复核通过后应用模型配置的请求（仅 user-service 调用）。
 * Implements: plan.md#3.2 /internal/ai/model-config/apply；spec.md#REQ-74、AC-92。
 */
public record ApplyModelConfigCommand(Long modelId, Map<String, Object> config) {
}
