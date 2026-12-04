package com.xjy.data.model;

/**
 * 分析引擎信息：最近一次自动分析的模型版本与去重有效样本数，以及当前运行状态。
 * 无分析记录时 modelVersion/sampleCount 为 null（不伪造）。
 * Implements: spec.md#REQ-46、AC-46；plan.md#3.2 `/api/v1/analysis/engine-info`（v3.39.0）。
 */
public record EngineInfoVO(String modelVersion, Long sampleCount, String status) {
}
