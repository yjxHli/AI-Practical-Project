package com.xjy.user.model;

/**
 * 密码重置命令（6 位以上，可纯数字/纯字母，修改后重新登录）。
 * Implements: spec.md#REQ-02、AC-65；plan.md#3.2 /admin/accounts/{id}/password-reset。
 */
public record PasswordResetCommand(String newPassword) {
}
