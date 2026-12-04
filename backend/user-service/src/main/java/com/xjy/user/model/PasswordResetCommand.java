package com.xjy.user.model;

/**
 * 密码重置命令（8 位以上含字母数字，修改后重新登录）。
 * Implements: spec.md#REQ-02、AC-65；plan.md#3.2 /admin/accounts/{id}/password-reset。
 */
public record PasswordResetCommand(String newPassword) {
}
