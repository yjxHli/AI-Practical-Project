package com.xjy.data.model;

import java.util.List;

/**
 * ai-service 预估请求（样本量+建议范围）。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/internal/ai/estimate`。
 */
public record EstimateRequest(long sampleSize, List<String> scopes) {
}
