package com.xjy.user.model;

import java.util.Map;

/**
 * 提交复核命令（高风操作：operationType + payload 快照）。
 * Implements: plan.md#3.2 /api/v1/admin/approvals；spec.md#REQ-74。
 */
public record ApprovalSubmitCommand(String operationType, Map<String, Object> payload) {
}
