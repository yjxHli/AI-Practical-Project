package com.xjy.data.model;

/**
 * 采集任务统计概览：启用任务数、今日执行次数、手工补录记录数。
 * Implements: spec.md#REQ-75、AC-93；plan.md#3.2 /api/v1/collect-tasks/stats。
 */
public record CollectTaskStatsVO(long enabledTaskCount, long todayExecutionCount,
                                 long manualRecordCount) {
}
