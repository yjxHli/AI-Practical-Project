package com.xjy.user.model;

/**
 * 登录响应（plan §3.2：{token, user}）。
 * Implements: plan.md#3.2 user-service 接口表；spec.md#REQ-01、AC-01。
 */
public record LoginResult(String token, UserView user) {
}
