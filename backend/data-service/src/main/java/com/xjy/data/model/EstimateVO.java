package com.xjy.data.model;

/**
 * 生成前预估结果：预计条数、预计耗时（秒）、样本量。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/api/v1/suggestions/pre-check`。
 */
public record EstimateVO(long estimatedCount, long estimatedDurationSeconds, long sampleSize) {
}
