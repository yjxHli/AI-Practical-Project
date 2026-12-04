package com.xjy.user.model;

import java.util.List;

/**
 * 登录用户视图（plan §3.2：user{role, permissions, dataScope, city}）。
 * Implements: plan.md#3.2 user-service 接口表；spec.md#REQ-01、REQ-63。
 */
public record UserView(String role, List<String> permissions, String dataScope, String city) {
}
