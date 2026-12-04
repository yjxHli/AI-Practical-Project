package com.xjy.user.model;

import java.time.LocalDateTime;

/**
 * 登录审计视图（仅 log_type=LOGIN）。
 * Implements: plan.md#3.2 /api/v1/audit/login-records（Page&lt;LoginRecordVO&gt;）；spec.md#REQ-24。
 */
public record LoginRecordVO(Long id, String accountName, String employeeNo, String loginResult,
                            String clientInfo, LocalDateTime operateTime,
                            String operateContent, String traceId) {
}
