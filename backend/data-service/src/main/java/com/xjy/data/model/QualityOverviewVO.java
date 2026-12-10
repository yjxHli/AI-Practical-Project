package com.xjy.data.model;

/**
 * 数据质量概览：待处理问题、重复、缺失、未匹配、规则与本周处置。
 * Implements: spec.md#REQ-57、AC-59；plan.md#3.2 `/api/v1/quality/overview`。
 */
public record QualityOverviewVO(
        long pendingCount,
        long duplicateCount,
        long missingCount,
        long unmatchedCount,
        long ruleTotal,
        long ruleEnabled,
        long ruleDisabled,
        long weeklyHandledCount,
        Double traceRatePercent) {
}
