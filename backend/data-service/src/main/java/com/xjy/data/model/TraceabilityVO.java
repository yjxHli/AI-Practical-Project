package com.xjy.data.model;

/**
 * 数据溯源核对视图：来源渠道/采集导入时间/原始链接（AC-95）；历史数据缺失时各字段显式返回“未提供”。
 * Implements: spec.md#REQ-03、REQ-75、AC-95；db-design.md#TABLE-16。
 */
public record TraceabilityVO(Long recordId, String sourceChannel, String collectedAt,
                             String sourceUrl) {
}
