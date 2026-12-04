package com.xjy.user.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xjy.context.UserContext;
import com.xjy.user.model.AccountCreateCommand;
import com.xjy.user.model.AccountUpdateCommand;
import com.xjy.user.model.AccountVO;
import com.xjy.user.model.ApprovalSubmittedVO;
import com.xjy.user.security.ApprovalOperationType;
import com.xjy.user.security.PermissionChecker;
import com.xjy.user.service.AccountService;
import com.xjy.user.service.ApprovalService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 账号管理 API 契约测试（T027；账号新增立即生效，停用/密码重置/角色权限变更提交复核）。
 * Implements: plan.md#3.2 /api/v1/admin/accounts；spec.md#REQ-02、REQ-74、AC-65、AC-73、AC-92。
 */
class AccountControllerTest {

    private static final AccountVO ACCOUNT = new AccountVO(1L, "zhangsan", "张三", "E001",
            "信息中心", "杭州", "TEACHER", "教师", "SCHOOL", "仅课程查询", "ACTIVE", null);

    private final AccountService accountService = mock(AccountService.class);
    private final ApprovalService approvalService = mock(ApprovalService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new AccountController(accountService, approvalService, new PermissionChecker()))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @BeforeEach
    void loginAsSysAdmin() {
        UserContext.set(new UserContext.CurrentUser(1L, List.of("系统管理员"),
                List.of("账号管理", "关键操作复核"), "ALL"));
    }

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    @DisplayName("GET /api/v1/admin/accounts 返回账号分页列表")
    void list_returnsAccountPage() throws Exception {
        Page<AccountVO> page = new Page<>(1, 10);
        page.setRecords(List.of(ACCOUNT));
        page.setTotal(1);
        when(accountService.list(1, 10, null, null, null)).thenReturn(page);

        mockMvc.perform(get("/api/v1/admin/accounts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.records[0].accountName").value("zhangsan"))
                .andExpect(jsonPath("$.data.records[0].roleName").value("教师"))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    @DisplayName("AC-65/AC-73 创建账号立即生效启用：直接返回账号视图，不提交复核")
    void ac65_create_directEffect() throws Exception {
        when(accountService.create(any(AccountCreateCommand.class))).thenReturn(ACCOUNT);

        mockMvc.perform(post("/api/v1/admin/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"张三\",\"accountName\":\"zhangsan\",\"password\":\"Passw0rd1\","
                                + "\"employeeNo\":\"E001\",\"department\":\"信息中心\",\"city\":\"杭州\","
                                + "\"roleCode\":\"TEACHER\",\"dataScope\":\"SCHOOL\",\"permissionNote\":\"仅课程查询\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.accountName").value("zhangsan"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        verify(accountService).create(any(AccountCreateCommand.class));
        verify(approvalService, never()).submit(any(ApprovalOperationType.class), anyMap(), anyLong());
    }

    @Test
    @DisplayName("POST 创建账号参数非法：400 显式 message")
    void create_invalidParam_returns400() throws Exception {
        doThrow(new ApiException(ErrorCode.PARAM_INVALID, "密码需 8 位以上且包含字母和数字"))
                .when(accountService).create(any(AccountCreateCommand.class));

        mockMvc.perform(post("/api/v1/admin/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"张三\",\"accountName\":\"zhangsan\",\"password\":\"short\","
                                + "\"employeeNo\":\"E001\",\"department\":\"信息中心\",\"city\":\"杭州\","
                                + "\"roleCode\":\"TEACHER\",\"dataScope\":\"SCHOOL\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }

    @Test
    @DisplayName("AC-92 停用账号属关键操作：提交复核（未即时停用）")
    void ac92_disable_submitsApproval() throws Exception {
        when(approvalService.submit(eq(ApprovalOperationType.ACCOUNT_DISABLE), anyMap(), eq(1L)))
                .thenReturn(new ApprovalSubmittedVO(11L));

        mockMvc.perform(put("/api/v1/admin/accounts/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalId").value(11));

        verify(accountService, never()).changeStatus(anyLong(), any());
    }

    @Test
    @DisplayName("启用账号非关键操作：直接生效")
    void enableAccount_directEffect() throws Exception {
        mockMvc.perform(put("/api/v1/admin/accounts/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        verify(accountService).changeStatus(1L, "ACTIVE");
        verify(approvalService, never()).submit(any(ApprovalOperationType.class), anyMap(), anyLong());
    }

    @Test
    @DisplayName("AC-92 密码重置属关键操作：提交复核（未即时重置）")
    void ac92_resetPassword_submitsApproval() throws Exception {
        when(approvalService.submit(eq(ApprovalOperationType.PASSWORD_RESET), anyMap(), eq(1L)))
                .thenReturn(new ApprovalSubmittedVO(12L));

        mockMvc.perform(put("/api/v1/admin/accounts/1/password-reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"NewPassw0rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalId").value(12));

        verify(accountService, never()).resetPassword(anyLong(), any());
    }

    @Test
    @DisplayName("角色与权限变更属关键操作：提交复核")
    void roleChange_submitsApproval() throws Exception {
        when(accountService.requiresReview(eq(1L), any(AccountUpdateCommand.class))).thenReturn(true);
        when(approvalService.submit(eq(ApprovalOperationType.ROLE_PERM_CHANGE), anyMap(), eq(1L)))
                .thenReturn(new ApprovalSubmittedVO(13L));

        mockMvc.perform(put("/api/v1/admin/accounts/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"张三\",\"employeeNo\":\"E001\",\"department\":\"信息中心\","
                                + "\"city\":\"杭州\",\"roleCode\":\"DATA_ANALYST\",\"dataScope\":\"ALL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalId").value(13));

        verify(accountService, never()).update(anyLong(), any(AccountUpdateCommand.class));
    }

    @Test
    @DisplayName("普通资料维护：直接生效")
    void profileUpdate_directEffect() throws Exception {
        when(accountService.requiresReview(eq(1L), any(AccountUpdateCommand.class))).thenReturn(false);
        when(accountService.update(eq(1L), any(AccountUpdateCommand.class))).thenReturn(ACCOUNT);

        mockMvc.perform(put("/api/v1/admin/accounts/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"张三\",\"employeeNo\":\"E001\",\"department\":\"信息中心\","
                                + "\"city\":\"杭州\",\"roleCode\":\"TEACHER\",\"dataScope\":\"SCHOOL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountName").value("zhangsan"));
    }

    @Test
    @DisplayName("POST /{id}/force-logout 强制下线")
    void forceLogout_returnsOk() throws Exception {
        mockMvc.perform(post("/api/v1/admin/accounts/1/force-logout"))
                .andExpect(status().isOk());

        verify(accountService).forceLogout(1L);
    }

    @Test
    @DisplayName("AC-74 无账号管理权限：403")
    void withoutPermission_returns403() throws Exception {
        UserContext.set(new UserContext.CurrentUser(4L, List.of("教师"),
                List.of("资源下载"), "SCHOOL"));

        mockMvc.perform(get("/api/v1/admin/accounts"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
