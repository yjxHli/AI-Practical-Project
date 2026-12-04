package com.xjy.user.model;

/**
 * 复核（通过/驳回）意见。
 * Implements: plan.md#3.2 /api/v1/admin/approvals/{id}/approve|reject。
 */
public record ApprovalReviewCommand(String comment) {
}
