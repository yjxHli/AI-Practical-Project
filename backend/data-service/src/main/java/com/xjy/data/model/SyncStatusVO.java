package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 数据同步状态（最近更新时间 + 季度更新标签）。
 * Implements: plan.md#3.2 /api/v1/global/data-sync-status；spec.md#REQ-40。
 */
public record SyncStatusVO(LocalDateTime lastUpdatedAt, String label) {
}
