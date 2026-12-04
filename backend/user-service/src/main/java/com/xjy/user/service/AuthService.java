package com.xjy.user.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.xjy.auth.AuthPrincipal;
import com.xjy.trace.TraceContext;
import com.xjy.user.auth.JwtService;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.LoginCommand;
import com.xjy.user.model.LoginResult;
import com.xjy.user.model.MeResult;
import com.xjy.user.model.OperationLog;
import com.xjy.user.model.SysAccount;
import com.xjy.user.model.UserView;
import com.xjy.user.security.RoleCode;
import com.xjy.user.security.RolePermissionRegistry;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import io.jsonwebtoken.JwtException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 登录 Service：凭据校验、登录审计落库、JWT 签发与当前用户查询。
 * Implements: spec.md#REQ-01、AC-01、AC-02；plan.md#1.2 UH-01、#1.4 AD-11、#3.2 接口表；
 * db-design.md（sys_account / operation_log，登录审计 log_type=LOGIN）。
 */
@Service
public class AuthService {

    private static final String LOG_TYPE_LOGIN = "LOGIN";
    private static final String LOGIN_RESULT_SUCCESS = "SUCCESS";
    private static final String LOGIN_RESULT_FAILED = "FAILED";
    private static final String CONTENT_SUCCESS = "登录成功";
    private static final String CONTENT_FAILED = "登录失败";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String LOGIN_PATH = "/api/v1/auth/login";
    private static final String BAD_CREDENTIAL_MESSAGE = "账号或密码错误";

    private final SysAccountMapper accountMapper;
    private final OperationLogMapper operationLogMapper;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final RolePermissionRegistry rolePermissionRegistry;
    private final Clock clock;

    public AuthService(SysAccountMapper accountMapper, OperationLogMapper operationLogMapper,
                       JwtService jwtService, PasswordEncoder passwordEncoder,
                       RolePermissionRegistry rolePermissionRegistry, Clock clock) {
        this.accountMapper = accountMapper;
        this.operationLogMapper = operationLogMapper;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.rolePermissionRegistry = rolePermissionRegistry;
        this.clock = clock;
    }

    public LoginResult login(LoginCommand command, String clientInfo) {
        if (command == null || isBlank(command.account()) || isBlank(command.password())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "账号和密码不能为空");
        }
        String accountName = command.account().trim();
        SysAccount account = accountMapper.selectOne(Wrappers.<SysAccount>lambdaQuery()
                .eq(SysAccount::getAccountName, accountName));

        if (account == null) {
            writeLoginAudit(null, null, accountName, LOGIN_RESULT_FAILED, CONTENT_FAILED, clientInfo);
            throw new ApiException(ErrorCode.UNAUTHORIZED, BAD_CREDENTIAL_MESSAGE);
        }
        if (!passwordEncoder.matches(command.password(), account.getPasswordHash())) {
            writeLoginAudit(account.getId(), account.getEmployeeNo(), accountName,
                    LOGIN_RESULT_FAILED, CONTENT_FAILED, clientInfo);
            throw new ApiException(ErrorCode.UNAUTHORIZED, BAD_CREDENTIAL_MESSAGE);
        }
        if (!STATUS_ACTIVE.equals(account.getStatus())) {
            writeLoginAudit(account.getId(), account.getEmployeeNo(), accountName,
                    LOGIN_RESULT_FAILED, CONTENT_FAILED, clientInfo);
            throw new ApiException(ErrorCode.UNAUTHORIZED, "账号已停用");
        }

        account.setLastLoginAt(LocalDateTime.now(clock));
        accountMapper.updateById(account);
        writeLoginAudit(account.getId(), account.getEmployeeNo(), accountName,
                LOGIN_RESULT_SUCCESS, CONTENT_SUCCESS, clientInfo);

        RoleCode role = RoleCode.fromCode(account.getRoleCode());
        List<String> permissions = rolePermissionRegistry.permissionLabels(account.getRoleCode());
        AuthPrincipal principal = new AuthPrincipal(account.getId(), accountName,
                List.of(role.getDisplayName()), permissions, account.getDataScope(),
                UUID.randomUUID().toString());
        String token = jwtService.issue(principal, command.rememberMe());

        return new LoginResult(token,
                new UserView(role.getDisplayName(), permissions, account.getDataScope(), account.getCity()));
    }

    public void logout(String token) {
        if (isBlank(token)) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "缺少登录凭证");
        }
        try {
            jwtService.revoke(token);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录");
        }
    }

    public MeResult me(String token) {
        if (isBlank(token)) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "缺少登录凭证");
        }
        AuthPrincipal principal;
        try {
            principal = jwtService.parse(token);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "登录已失效，请重新登录");
        }

        SysAccount account = accountMapper.selectById(principal.getUserId());
        if (account == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "账号不存在或已停用");
        }
        RoleCode role = RoleCode.fromCode(account.getRoleCode());
        List<String> permissions = rolePermissionRegistry.permissionLabels(account.getRoleCode());
        UserView user = new UserView(role.getDisplayName(), permissions,
                account.getDataScope(), account.getCity());
        return new MeResult(user, permissions);
    }

    private void writeLoginAudit(Long accountId, String employeeNo, String accountName,
                                 String loginResult, String content, String clientInfo) {
        OperationLog log = new OperationLog();
        log.setLogType(LOG_TYPE_LOGIN);
        log.setAccountId(accountId);
        log.setEmployeeNo(employeeNo);
        log.setAccountName(accountName);
        log.setLoginResult(loginResult);
        log.setClientInfo(clientInfo);
        log.setOperateTime(LocalDateTime.now(clock));
        log.setOperateContent(content);
        log.setRequestPath(LOGIN_PATH);
        log.setTraceId(TraceContext.currentTraceId());
        operationLogMapper.insert(log);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
