package com.xjy.data.model;

import java.util.List;

/**
 * 数据覆盖与质量卡响应：数据来源仅导入；导入渠道统计；质量评分（1 位小数）；最近导入与质量报告下载入口。
 * 不包含外部数据源分类与覆盖率百分比（v2.21 裁决）。
 * Implements: spec.md#REQ-36、AC-38；plan.md#3.2 DataQualityCardVO。
 */
public record DataQualityCardVO(
    String subtitle,
    List<ChannelStat> channels,
    long formalRecordCount,
    long softwareJobCount,
    Double qualityScorePercent,
    List<RecentImportTaskVO> recentImports,
    String qualityReportDownloadUrl) {

    /** 导入渠道统计：人工导入/采集任务/手工补录（手工补录按日聚合批次）。 */
    public record ChannelStat(String channel, long batchCount, long recordCount) {
    }
}
