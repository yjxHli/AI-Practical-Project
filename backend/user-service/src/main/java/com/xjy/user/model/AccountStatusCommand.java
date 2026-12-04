package com.xjy.user.model;

/**
 * 账号启用/停用命令（ACTIVE / DISABLED）。
 * Implements: spec.md#REQ-02、AC-65；plan.md#3.2 /admin/accounts/{id}/status。
 */
public record AccountStatusCommand(String status) {
}
