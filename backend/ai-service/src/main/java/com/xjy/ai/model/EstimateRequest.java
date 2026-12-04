package com.xjy.ai.model;

import java.util.List;

/**
 * 建议生成预估请求（data-service 传入样本量与建议范围）。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/internal/ai/estimate`。
 */
public record EstimateRequest(long sampleSize, List<String> scopes) {
}
