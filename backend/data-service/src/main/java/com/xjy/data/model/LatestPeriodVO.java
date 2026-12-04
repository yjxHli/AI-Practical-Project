package com.xjy.data.model;

import java.time.LocalDate;

/**
 * 最新有数据周期：用于页面首次进入时自动回退到最近有数据的季度，避免默认当前季度为空。
 * 无任何有效数据时三个字段均为 null。
 * Implements: spec.md#REQ-12、REQ-13；plan.md#3.2 `/api/v1/dashboard/latest-period`。
 */
public record LatestPeriodVO(LocalDate latestPublishDate, String periodType, String periodValue) {
}
