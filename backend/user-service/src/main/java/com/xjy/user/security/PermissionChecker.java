package com.xjy.user.security;

import com.xjy.context.UserContext;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * 服务内细粒度权限校验（独立于网关，双重裁决）。
 * Implements: spec.md#REQ-63（RBAC 最小授权）、AC-74；plan.md#1.2 UH-14、plan.md#2.4。
 */
@Component
public class PermissionChecker {

    private static final String AUDITOR_ROLE = RoleCode.AUDITOR.getDisplayName();

    public void require(PermissionPoint point) {
        UserContext.CurrentUser current = requireLogin();
        if (!current.permPoints().contains(point.getLabel())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "无权限执行该操作");
        }
    }

    /**
     * 审计员仅只读：任何写操作显式拒绝（UH-14）。
     */
    public void requireWritable() {
        UserContext.CurrentUser current = requireLogin();
        if (current.roles().contains(AUDITOR_ROLE)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "审计员仅只读");
        }
    }

    private static UserContext.CurrentUser requireLogin() {
        UserContext.CurrentUser current = UserContext.current();
        if (current == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "缺少登录凭证");
        }
        return current;
    }
}
