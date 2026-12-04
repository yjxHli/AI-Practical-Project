package com.xjy.user.controller;

import com.xjy.user.model.LoginCommand;
import com.xjy.user.model.LoginResult;
import com.xjy.user.model.MeResult;
import com.xjy.user.model.UserView;
import com.xjy.user.service.AuthService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * auth API 契约测试（T025）。
 * Implements: plan.md#3.2 user-service 接口表；spec.md#REQ-01、AC-01、AC-02。
 */
class AuthControllerTest {

    private static final String LOGIN_BODY =
            "{\"account\":\"zhangsan\",\"password\":\"Passw0rd1\",\"rememberMe\":true}";
    private static final UserView USER =
            new UserView("系统管理员", List.of("账号管理", "参数配置"), "ALL", "杭州");

    private final AuthService authService = mock(AuthService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new AuthController(authService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    @DisplayName("POST /api/v1/auth/login 成功：返回 token + user{role,permissions,dataScope,city}")
    void login_success_returnsTokenAndUserContract() throws Exception {
        when(authService.login(any(LoginCommand.class), anyString()))
                .thenReturn(new LoginResult("jwt-token", USER));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.token").value("jwt-token"))
                .andExpect(jsonPath("$.data.user.role").value("系统管理员"))
                .andExpect(jsonPath("$.data.user.permissions[0]").value("账号管理"))
                .andExpect(jsonPath("$.data.user.dataScope").value("ALL"))
                .andExpect(jsonPath("$.data.user.city").value("杭州"));

        verify(authService).login(
                org.mockito.ArgumentMatchers.argThat(cmd -> cmd != null && cmd.rememberMe()), anyString());
    }

    @Test
    @DisplayName("AC-02 凭据错误：401 且显式 message，不返回会话数据")
    void login_wrongCredential_returns401WithExplicitMessage() throws Exception {
        when(authService.login(any(LoginCommand.class), anyString()))
                .thenThrow(new ApiException(ErrorCode.UNAUTHORIZED, "账号或密码错误"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("账号或密码错误"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @DisplayName("POST /api/v1/auth/login 参数不合法：400")
    void login_invalidParam_returns400() throws Exception {
        when(authService.login(any(LoginCommand.class), anyString()))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "账号和密码不能为空"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"))
                .andExpect(jsonPath("$.message").value("账号和密码不能为空"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/logout 无凭证：401")
    void logout_withoutToken_returns401() throws Exception {
        doThrow(new ApiException(ErrorCode.UNAUTHORIZED, "缺少登录凭证"))
                .when(authService).logout(isNull());

        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("缺少登录凭证"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/logout 携带 Bearer token：吊销并返回成功")
    void logout_withBearerToken_revokesToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer jwt-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        verify(authService).logout("jwt-token");
    }

    @Test
    @DisplayName("GET /api/v1/auth/me 无凭证：401")
    void me_withoutToken_returns401() throws Exception {
        when(authService.me(isNull()))
                .thenThrow(new ApiException(ErrorCode.UNAUTHORIZED, "缺少登录凭证"));

        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me 成功：返回 user + permissionPoints")
    void me_withToken_returnsUserAndPermissionPoints() throws Exception {
        when(authService.me("jwt-token"))
                .thenReturn(new MeResult(USER, List.of("账号管理", "参数配置")));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer jwt-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.user.role").value("系统管理员"))
                .andExpect(jsonPath("$.data.permissionPoints[0]").value("账号管理"));

        verify(authService).me("jwt-token");
    }
}
