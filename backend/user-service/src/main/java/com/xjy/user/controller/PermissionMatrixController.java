package com.xjy.user.controller;

import com.xjy.user.model.PermissionMatrixVO;
import com.xjy.user.security.PermissionPoint;
import com.xjy.user.security.RoleCode;
import com.xjy.user.security.RolePermissionRegistry;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

/**
 * 权限矩阵只读接口：17 项权限点 × 七类角色（仅 GET，无维护入口）。
 * Implements: spec.md#REQ-63、AC-75；plan.md#1.2 GAP-05、#3.2 /admin/permission-matrix。
 */
@RestController
@RequestMapping("/api/v1/admin/permission-matrix")
public class PermissionMatrixController {

    private final RolePermissionRegistry rolePermissionRegistry;

    public PermissionMatrixController(RolePermissionRegistry rolePermissionRegistry) {
        this.rolePermissionRegistry = rolePermissionRegistry;
    }

    @GetMapping
    public Result<PermissionMatrixVO> matrix() {
        List<PermissionMatrixVO.RoleView> roles = Arrays.stream(RoleCode.values())
                .map(role -> new PermissionMatrixVO.RoleView(role.name(), role.getDisplayName()))
                .toList();

        List<PermissionMatrixVO.PermissionRow> permissions =
                rolePermissionRegistry.permissionPoints().stream()
                        .map(point -> new PermissionMatrixVO.PermissionRow(
                                point.name(), point.getLabel(), grantsOf(point)))
                        .toList();

        return Result.success(new PermissionMatrixVO(roles, permissions));
    }

    private List<Boolean> grantsOf(PermissionPoint point) {
        return Arrays.stream(RoleCode.values())
                .map(role -> rolePermissionRegistry.isGranted(role.name(), point))
                .toList();
    }
}
