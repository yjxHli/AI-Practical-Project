package com.xjy.user.model;

import java.time.LocalDateTime;

/**
 * 操作日志视图（仅 log_type=OPERATION）。
 * Implements: plan.md#3.2 /api/v1/audit/logs（Page&lt;AuditLogVO&gt;）；spec.md#REQ-24、REQ-64、AC-66。
 */
public record AuditLogVO(Long id, Long accountId, String employeeNo, String accountName,
                         LocalDateTime operateTime, String operateContent,
                         String requestPath, String traceId) {
}
