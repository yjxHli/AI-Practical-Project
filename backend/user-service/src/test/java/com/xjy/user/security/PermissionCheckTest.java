package com.xjy.user.security;

import com.xjy.auth.UserHeaders;
import com.xjy.context.UserContext;
import com.xjy.context.UserContextFilter;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 服务内细粒度权限校验测试（T029/T030）。
 * Implements: spec.md#REQ-63、AC-03、AC-74；plan.md#1.2 UH-14、#2.4 UserContext。
 */
class PermissionCheckTest {

    private final PermissionChecker checker = new PermissionChecker();

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    @DisplayName("UH-14 未登录（无用户上下文）：401")
    void withoutUserContext_unauthorized() {
        assertThatThrownBy(() -> checker.require(PermissionPoint.ACCOUNT_MANAGE))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }

    @Test
    @DisplayName("AC-03 持有权限点：校验通过")
    void grantedPermission_passes() {
        UserContext.set(new UserContext.CurrentUser(1L, List.of("系统管理员"),
                List.of("账号管理"), "ALL"));

        checker.require(PermissionPoint.ACCOUNT_MANAGE);
    }

    @Test
    @DisplayName("AC-74 未持有权限点：403 显式拒绝")
    void missingPermission_forbidden() {
        UserContext.set(new UserContext.CurrentUser(4L, List.of("教师"),
                List.of("资源下载"), "SCHOOL"));

        assertThatThrownBy(() -> checker.require(PermissionPoint.ACCOUNT_MANAGE))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    @DisplayName("UH-14 审计员仅只读：写操作被拒绝")
    void uh14_auditor_isReadOnly() {
        UserContext.set(new UserContext.CurrentUser(3L, List.of("审计员"),
                List.of("审计查看", "审计导出"), "READONLY"));

        assertThatThrownBy(checker::requireWritable)
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    @DisplayName("AC-03 非审计员可执行写操作")
    void nonAuditor_isWritable() {
        UserContext.set(new UserContext.CurrentUser(5L, List.of("数据分析员"),
                List.of("数据导入"), "ALL"));

        checker.requireWritable();
    }

    @Test
    @DisplayName("T030 UserContextFilter 读取网关注入头，并在请求结束后清理")
    void userContextFilter_readsGatewayHeadersAndClearsAfterRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(UserHeaders.USER_ID, "7");
        request.addHeader(UserHeaders.USER_ROLES, UserHeaders.encodeValue("审计员"));
        request.addHeader(UserHeaders.PERM_POINTS,
                UserHeaders.encodeValue("审计查看") + "," + UserHeaders.encodeValue("审计导出"));
        request.addHeader(UserHeaders.DATA_SCOPE, UserHeaders.encodeValue("READONLY"));

        AtomicReference<UserContext.CurrentUser> captured = new AtomicReference<>();
        new UserContextFilter().doFilter(request, new MockHttpServletResponse(),
                (req, res) -> captured.set(UserContext.current()));

        assertThat(captured.get()).isNotNull();
        assertThat(captured.get().userId()).isEqualTo(7L);
        assertThat(captured.get().roles()).containsExactly("审计员");
        assertThat(captured.get().permPoints()).containsExactly("审计查看", "审计导出");
        assertThat(captured.get().dataScope()).isEqualTo("READONLY");
        assertThat(UserContext.current()).isNull();
    }
}
