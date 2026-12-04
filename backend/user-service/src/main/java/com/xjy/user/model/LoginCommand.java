package com.xjy.user.model;

/**
 * 登录请求（plan §3.2：{account, password, rememberMe}）。
 * Implements: plan.md#3.2 user-service 接口表；spec.md#REQ-01。
 */
public record LoginCommand(String account, String password, boolean rememberMe) {
}
