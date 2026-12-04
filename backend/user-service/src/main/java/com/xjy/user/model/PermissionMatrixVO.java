package com.xjy.user.model;

import java.util.List;

/**
 * 权限矩阵只读视图（17 权限点 × 六角色，角色顺序固定）。
 * Implements: spec.md#REQ-63、AC-75；plan.md#3.2 /admin/permission-matrix。
 */
public record PermissionMatrixVO(List<RoleView> roles, List<PermissionRow> permissions) {

    public record RoleView(String code, String name) {
    }

    public record PermissionRow(String code, String label, List<Boolean> grants) {
    }
}
