package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 数据更新通知（由导入任务完成/失败派生）。
 * Implements: plan.md#3.2 /api/v1/global/notifications；spec.md#REQ-40。
 */
public record NotificationVO(String taskCode, String status, String message, LocalDateTime occurredAt) {
}
