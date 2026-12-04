package com.xjy.ai.model;

/**
 * 模型回显：不含 API Key/密文（AC-69 保存后不可再查看）。
 * Implements: spec.md#REQ-67、AC-69；plan.md#3.2 ModelVO（Key 不回显）。
 */
public record ModelVO(Long modelId, String modelName, String provider, String accessType,
                      String baseUrl, String status, String statusLabel, String remark) {
}
