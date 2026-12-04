package com.xjy.curriculum.model;

/**
 * 标签同步结果：本次写入副本数与源标签总数。
 * Implements: spec.md#REQ-53、AC-53；plan.md#3.2 `/course-updates/tag-sync`。
 */
public record TagSyncResultVO(int synced, int total) {
}
