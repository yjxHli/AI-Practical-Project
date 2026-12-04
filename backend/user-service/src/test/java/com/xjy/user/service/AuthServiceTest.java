package com.xjy.user.service;

import com.xjy.auth.AuthPrincipal;
import com.xjy.trace.TraceContext;
import com.xjy.user.auth.JwtService;
import com.xjy.user.auth.TokenBlacklist;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.LoginCommand;
import com.xjy.user.model.LoginResult;
import com.xjy.user.model.OperationLog;
import com.xjy.user.model.SysAccount;
import com.xjy.user.security.RolePermissionRegistry;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 登录 Service 表格驱动测试（T023）。
 * Implements: spec.md#REQ-01、AC-01、AC-02；plan.md#1.2 UH-01；db-design.md（sys_account/operation_log）。
 */
class AuthServiceTest {

    private static final String SECRET = "user-service-test-secret-0123456789abcdef-0123456789";
    private static final String RAW_PASSWORD = "Passw0rd1";
    private static final String CLIENT_INFO = "127.0.0.1/test-agent";

    private final SysAccountMapper accountMapper = mock(SysAccountMapper.class);
    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);
    private final TokenBlacklist blacklist = mock(TokenBlacklist.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final JwtService jwtService =
            new JwtService(SECRET, Duration.ofHours(2), Duration.ofDays(7), blacklist);
    private final Clock clock =
            Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final AuthService authService = new AuthService(accountMapper, operationLogMapper,
            jwtService, passwordEncoder, new RolePermissionRegistry(), clock);

    @AfterEach
    void clearTrace() {
        TraceContext.clear();
    }

    @Test
    @DisplayName("AC-01 凭据正确：签发携带角色/权限点/数据范围的 JWT，并记录登录成功审计")
    void ac01_correctCredential_issuesTokenCarryingRolePermissionsAndDataScope() {
        when(accountMapper.selectOne(any())).thenReturn(account("ACTIVE", "SYS_ADMIN"));
        TraceContext.set("trace-login-1");

        LoginResult result = authService.login(new LoginCommand("zhangsan", RAW_PASSWORD, false), CLIENT_INFO);

        assertThat(result.token()).isNotBlank();
        assertThat(result.user().role()).isEqualTo("系统管理员");
        assertThat(result.user().permissions()).contains("账号管理", "参数配置", "关键操作复核");
        assertThat(result.user().dataScope()).isEqualTo("ALL");
        assertThat(result.user().city()).isEqualTo("杭州");

        AuthPrincipal principal = jwtService.parse(result.token());
        assertThat(principal.getUserId()).isEqualTo(1L);
        assertThat(principal.getRoles()).containsExactly("系统管理员");
        assertThat(principal.getPermPoints()).contains("账号管理", "参数配置");
        assertThat(principal.getDataScope()).isEqualTo("ALL");

        ArgumentCaptor<SysAccount> accountCaptor = ArgumentCaptor.forClass(SysAccount.class);
        verify(accountMapper).updateById(accountCaptor.capture());
        assertThat(accountCaptor.getValue().getLastLoginAt())
                .isEqualTo(LocalDateTime.of(2026, 11, 27, 10, 0));

        OperationLog audit = captureSingleAudit();
        assertThat(audit.getLogType()).isEqualTo("LOGIN");
        assertThat(audit.getAccountId()).isEqualTo(1L);
        assertThat(audit.getAccountName()).isEqualTo("zhangsan");
        assertThat(audit.getLoginResult()).isEqualTo("SUCCESS");
        assertThat(audit.getOperateContent()).isEqualTo("登录成功");
        assertThat(audit.getClientInfo()).isEqualTo(CLIENT_INFO);
        assertThat(audit.getTraceId()).isEqualTo("trace-login-1");
    }

    @Test
    @DisplayName("AC-02 凭据错误：显式 401 提示，不签发 token，落登录失败审计")
    void ac02_wrongPassword_explicitFailureWithoutToken() {
        when(accountMapper.selectOne(any())).thenReturn(account("ACTIVE", "DATA_ANALYST"));

        assertThatThrownBy(() ->
                authService.login(new LoginCommand("zhangsan", "wrong-password", false), CLIENT_INFO))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED);
                    assertThat(ex.getMessage()).isEqualTo("账号或密码错误");
                });

        verify(accountMapper, never()).updateById(any(SysAccount.class));
        OperationLog audit = captureSingleAudit();
        assertThat(audit.getLoginResult()).isEqualTo("FAILED");
        assertThat(audit.getOperateContent()).isEqualTo("登录失败");
        assertThat(audit.getAccountId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("AC-02 未知账号：账号/密码错误提示一致，审计 account_id 为空")
    void ac02_unknownAccount_failureAuditWithNullAccountId() {
        when(accountMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() ->
                authService.login(new LoginCommand("nobody", RAW_PASSWORD, false), CLIENT_INFO))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED);
                    assertThat(ex.getMessage()).isEqualTo("账号或密码错误");
                });

        OperationLog audit = captureSingleAudit();
        assertThat(audit.getAccountId()).isNull();
        assertThat(audit.getAccountName()).isEqualTo("nobody");
        assertThat(audit.getLoginResult()).isEqualTo("FAILED");
    }

    @Test
    @DisplayName("UH-01 停用账号：拒绝登录并显式提示，不签发 token")
    void uh01_disabledAccount_rejectedExplicitly() {
        when(accountMapper.selectOne(any())).thenReturn(account("DISABLED", "TEACHER"));

        assertThatThrownBy(() ->
                authService.login(new LoginCommand("zhangsan", RAW_PASSWORD, false), CLIENT_INFO))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED);
                    assertThat(ex.getMessage()).isEqualTo("账号已停用");
                });

        verify(accountMapper, never()).updateById(any(SysAccount.class));
        assertThat(captureSingleAudit().getLoginResult()).isEqualTo("FAILED");
    }

    @Test
    @DisplayName("REQ-01 记住我：签发长效 token（7 天）")
    void rememberMe_issuesLongerLivedToken() {
        when(accountMapper.selectOne(any())).thenReturn(account("ACTIVE", "AUDITOR"));

        LoginResult remembered = authService.login(
                new LoginCommand("zhangsan", RAW_PASSWORD, true), CLIENT_INFO);

        assertThat(ttlOf(remembered.token())).isEqualTo(Duration.ofDays(7));
    }

    @Test
    @DisplayName("AC-02 缺少账号或密码：400 参数错误且不落审计")
    void ac02_blankCredential_paramInvalidWithoutAudit() {
        assertThatThrownBy(() -> authService.login(new LoginCommand(" ", "x", false), CLIENT_INFO))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));

        verifyNoInteractions(operationLogMapper);
    }

    private SysAccount account(String status, String roleCode) {
        SysAccount account = new SysAccount();
        account.setId(1L);
        account.setAccountName("zhangsan");
        account.setName("张三");
        account.setEmployeeNo("E001");
        account.setDepartment("信息中心");
        account.setCity("杭州");
        account.setRoleCode(roleCode);
        account.setDataScope("ALL");
        account.setStatus(status);
        account.setPasswordHash(passwordEncoder.encode(RAW_PASSWORD));
        return account;
    }

    private OperationLog captureSingleAudit() {
        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(operationLogMapper).insert(captor.capture());
        return captor.getValue();
    }

    private static Duration ttlOf(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return Duration.ofMillis(claims.getExpiration().getTime() - claims.getIssuedAt().getTime());
    }
}
