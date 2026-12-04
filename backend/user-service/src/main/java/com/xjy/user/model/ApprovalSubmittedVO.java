package com.xjy.user.model;

/**
 * 复核单提交结果（待复核）。
 * Implements: plan.md#3.2 /api/v1/admin/approvals 返回 {approvalId}。
 */
public record ApprovalSubmittedVO(Long approvalId) {
}
