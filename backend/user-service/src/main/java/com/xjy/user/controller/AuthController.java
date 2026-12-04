package com.xjy.user.controller;

import com.xjy.user.model.LoginCommand;
import com.xjy.user.model.LoginResult;
import com.xjy.user.model.MeResult;
import com.xjy.user.service.AuthService;
import com.xjy.web.Result;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口：登录 / 退出 / 当前用户（薄 Controller，业务逻辑在 AuthService）。
 * Implements: plan.md#3.2 user-service 接口表（/api/v1/auth/login|logout|me）；spec.md#REQ-01。
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final int CLIENT_INFO_MAX_LENGTH = 255;

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Result<LoginResult> login(@RequestBody LoginCommand command, HttpServletRequest request) {
        return Result.success(authService.login(command, clientInfo(request)));
    }

    @PostMapping("/logout")
    public Result<Void> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        authService.logout(tokenOf(authorization));
        return Result.success(null);
    }

    @GetMapping("/me")
    public Result<MeResult> me(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return Result.success(authService.me(tokenOf(authorization)));
    }

    private static String tokenOf(String authorization) {
        if (authorization == null) {
            return null;
        }
        String trimmed = authorization.trim();
        if (trimmed.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return trimmed.substring(BEARER_PREFIX.length()).trim();
        }
        return trimmed;
    }

    private static String clientInfo(HttpServletRequest request) {
        String userAgent = request.getHeader(HttpHeaders.USER_AGENT);
        String clientInfo = request.getRemoteAddr() + (userAgent == null ? "" : " " + userAgent);
        return clientInfo.length() > CLIENT_INFO_MAX_LENGTH
                ? clientInfo.substring(0, CLIENT_INFO_MAX_LENGTH)
                : clientInfo;
    }
}
