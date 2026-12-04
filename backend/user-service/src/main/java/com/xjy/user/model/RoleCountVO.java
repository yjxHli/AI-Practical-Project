package com.xjy.user.model;

/**
 * 角色人数分布项。
 * Implements: spec.md#REQ-64、AC-76（角色分布合计=账号总数）。
 */
public record RoleCountVO(String roleCode, String roleName, long count) {
}
