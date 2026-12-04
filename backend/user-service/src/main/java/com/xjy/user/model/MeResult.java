package com.xjy.user.model;

import java.util.List;

/**
 * 当前用户与权限响应（plan §3.2：user + permissionPoints）。
 * Implements: plan.md#3.2 user-service 接口表；spec.md#REQ-63。
 */
public record MeResult(UserView user, List<String> permissionPoints) {
}
