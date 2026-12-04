package com.xjy.user.model;

import java.time.LocalDateTime;

/**
 * 账号视图（不含密码哈希）。
 * Implements: plan.md#3.2 AccountVO；spec.md#REQ-02、REQ-64。
 */
public record AccountVO(Long id, String accountName, String name, String employeeNo,
                        String department, String city, String roleCode, String roleName,
                        String dataScope, String permissionNote, String status,
                        LocalDateTime lastLoginAt) {
}
