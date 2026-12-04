package com.xjy.user.model;

import java.time.LocalDateTime;

/**
 * 复核单视图。
 * Implements: plan.md#3.2 /api/v1/admin/approvals；spec.md#REQ-74、AC-92。
 */
public record ApprovalVO(Long approvalId, String operationType, String operationTypeName,
                         String payload, Long submitterId, Long reviewerId,
                         String status, String statusName, String reviewComment,
                         LocalDateTime createdAt, LocalDateTime reviewedAt) {
}
