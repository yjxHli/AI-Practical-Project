package com.xjy.data.model;

/**
 * 导入概览统计：本周任务数（按状态分组：已完成/分析中/待处理）、今日处理记录与去重后有效记录数、
 * 自动分析耗时（含模型版本与队列优先级；尚无分析记录时三者为 null，不伪造数值）。
 * Implements: spec.md#REQ-55、AC-83；plan.md#3.2 ImportOverviewVO。
 */
public record ImportOverviewVO(long weekCompletedCount, long weekAnalyzingCount, long weekPendingCount,
                               long todayProcessedRecords, long todayValidRecords,
                               Long analysisDurationMs, String modelVersion, String queuePriority) {
}
