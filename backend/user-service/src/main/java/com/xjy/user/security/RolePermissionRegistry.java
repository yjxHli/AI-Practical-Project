package com.xjy.user.security;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 角色授权内置常量（17 项权限点 × 六类角色的 RBAC 矩阵，只读、无维护入口）。
 * 推导依据（用户裁决 2026-11-27：按职责表推导）：
 * - spec.md §3 角色职责表与 REQ-63/REQ-74 权限边界；
 * - plan.md §3.1 页面与功能区可见性。
 * 其中「报告审阅」「评审意见」spec 未显式枚举角色，按职责表推导归专业负责人（待评审确认）。
 * Implements: spec.md#REQ-63、AC-75；db-design.md#TABLE-03 废止说明（角色授权代码常量）。
 */
@Component
public class RolePermissionRegistry {

    private static final Map<RoleCode, Set<PermissionPoint>> MATRIX = buildMatrix();

    /**
     * 角色被授予的权限点（按权限点枚举声明顺序返回，供登录/当前用户响应使用）。
     */
    public List<String> permissionLabels(String roleCode) {
        return MATRIX.getOrDefault(RoleCode.fromCode(roleCode), Set.of()).stream()
                .map(PermissionPoint::getLabel)
                .toList();
    }

    /**
     * 指定角色是否被授予某权限点（权限矩阵只读视图使用）。
     */
    public boolean isGranted(String roleCode, PermissionPoint point) {
        return MATRIX.getOrDefault(RoleCode.fromCode(roleCode), Set.of()).contains(point);
    }

    /**
     * 17 项权限点常量清单（按声明顺序）。
     */
    public List<PermissionPoint> permissionPoints() {
        return List.of(PermissionPoint.values());
    }

    private static Map<RoleCode, Set<PermissionPoint>> buildMatrix() {
        Map<RoleCode, Set<PermissionPoint>> matrix = new EnumMap<>(RoleCode.class);

        // 系统管理员：账号/参数/任务调度（预留）/备份恢复（运维执行）/模型配置；plan §3.1 数据导入（查看）、
        // 审计日志只读；REQ-74 另一名系统管理员可复核关键操作。
        matrix.put(RoleCode.SYS_ADMIN, EnumSet.of(
                PermissionPoint.ACCOUNT_MANAGE,
                PermissionPoint.PARAM_CONFIG,
                PermissionPoint.TASK_SCHEDULE,
                PermissionPoint.BACKUP_RESTORE,
                PermissionPoint.MODEL_CONFIG,
                PermissionPoint.DATA_IMPORT,
                PermissionPoint.AUDIT_VIEW,
                PermissionPoint.KEY_OPERATION_APPROVAL));

        // 安全管理员：三员分立下的安全策略与关键操作复核（含参数配置、模型 Key）。
        matrix.put(RoleCode.SEC_ADMIN, EnumSet.of(
                PermissionPoint.KEY_OPERATION_APPROVAL));

        // 审计员：仅只读（REQ-63），可查看并导出审计报表（REQ-24/REQ-25）。
        matrix.put(RoleCode.AUDITOR, EnumSet.of(
                PermissionPoint.AUDIT_VIEW,
                PermissionPoint.AUDIT_EXPORT));

        // 专业负责人：审阅与确认专业调整建议；报告审阅/评审意见为推导项（spec 未枚举，待评审）。
        matrix.put(RoleCode.MAJOR_LEADER, EnumSet.of(
                PermissionPoint.SUGGESTION_REVIEW,
                PermissionPoint.REPORT_REVIEW,
                PermissionPoint.EXPERT_OPINION));

        // 教师：课程资源下载（REQ-27；项目资源下载本期不实现）。
        matrix.put(RoleCode.TEACHER, EnumSet.of(
                PermissionPoint.RESOURCE_DOWNLOAD));

        // 数据分析员：数据导入/质量管理/标签维护/标签校正/报告编制（REQ-63 角色职责）。
        matrix.put(RoleCode.DATA_ANALYST, EnumSet.of(
                PermissionPoint.DATA_IMPORT,
                PermissionPoint.DATA_QUALITY,
                PermissionPoint.TAG_MAINTAIN,
                PermissionPoint.TAG_CORRECT,
                PermissionPoint.REPORT_COMPILE));

        // 超级管理员（2026-12-04 用户裁决）：拥有全部权限点，可查看所有页面与功能。
        matrix.put(RoleCode.SUPER_ADMIN, EnumSet.allOf(PermissionPoint.class));

        Map<RoleCode, Set<PermissionPoint>> immutable = new EnumMap<>(RoleCode.class);
        matrix.forEach((role, points) -> immutable.put(role, Collections.unmodifiableSet(points)));
        return Collections.unmodifiableMap(immutable);
    }
}
