package com.xjy.user.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xjy.context.UserContext;
import com.xjy.user.model.ApprovalSubmitCommand;
import com.xjy.user.model.ApprovalSubmittedVO;
import com.xjy.user.model.ApprovalVO;
import com.xjy.user.security.PermissionChecker;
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

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
 * 关键操作复核 API 契约测试（T284）。
 * Implements: plan.md#3.2 /api/v1/admin/approvals；spec.md#REQ-74、AC-92。
 */
class ApprovalControllerTest {

    private final ApprovalService approvalService = mock(ApprovalService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ApprovalController(approvalService, new PermissionChecker()))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @BeforeEach
    void loginAsSysAdmin() {
        UserContext.set(new UserContext.CurrentUser(1L, List.of("系统管理员"),
                List.of("关键操作复核"), "ALL"));
    }

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    @DisplayName("GET /api/v1/admin/approvals 返回复核单分页（可按状态筛选）")
    void list_returnsApprovalPage() throws Exception {
        Page<ApprovalVO> page = new Page<>(1, 10);
        page.setRecords(List.of(new ApprovalVO(10L, "PASSWORD_RESET", "密码重置",
                "{\"accountId\":5}", 1L, null, "PENDING", "待复核", null,
                LocalDateTime.now(), null)));
        page.setTotal(1);
        when(approvalService.list(isNull(), eq(1L), eq(10L))).thenReturn(page);

        mockMvc.perform(get("/api/v1/admin/approvals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.records[0].approvalId").value(10))
                .andExpect(jsonPath("$.data.records[0].operationTypeName").value("密码重置"))
                .andExpect(jsonPath("$.data.records[0].statusName").value("待复核"))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    @DisplayName("GET 按状态筛选：status=PENDING 透传")
    void list_withStatusFilter() throws Exception {
        Page<ApprovalVO> page = new Page<>(1, 10);
        page.setRecords(List.of());
        when(approvalService.list(eq("PENDING"), eq(1L), eq(10L))).thenReturn(page);

        mockMvc.perform(get("/api/v1/admin/approvals").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
    }

    @Test
    @DisplayName("POST /api/v1/admin/approvals 提交复核返回 approvalId（待复核）")
    void submit_returnsApprovalId() throws Exception {
        when(approvalService.submit(any(ApprovalSubmitCommand.class), eq(1L)))
                .thenReturn(new ApprovalSubmittedVO(10L));

        mockMvc.perform(post("/api/v1/admin/approvals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operationType\":\"PASSWORD_RESET\","
                                + "\"payload\":{\"accountId\":5,\"newPassword\":\"NewPassw0rd\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.approvalId").value(10));

        verify(approvalService).submit(any(ApprovalSubmitCommand.class), eq(1L));
    }

    @Test
    @DisplayName("AC-92 复核通过：调用复核编排")
    void approve_returnsOk() throws Exception {
        mockMvc.perform(post("/api/v1/admin/approvals/10/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"同意\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        verify(approvalService).approve(10L, "同意", 1L);
    }

    @Test
    @DisplayName("AC-92 复核驳回：调用驳回编排")
    void reject_returnsOk() throws Exception {
        mockMvc.perform(post("/api/v1/admin/approvals/10/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"不允许\"}"))
                .andExpect(status().isOk());

        verify(approvalService).reject(10L, "不允许", 1L);
    }

    @Test
    @DisplayName("AC-92 无复核权限角色（教师）：403")
    void withoutReviewPermission_forbidden() throws Exception {
        UserContext.set(new UserContext.CurrentUser(4L, List.of("教师"),
                List.of("资源下载"), "SCHOOL"));

        mockMvc.perform(get("/api/v1/admin/approvals"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("AC-92 复核人=提交人本人：403")
    void reviewerEqualsSubmitter_forbidden() throws Exception {
        doThrow(new ApiException(ErrorCode.FORBIDDEN, "复核人不得为提交人本人"))
                .when(approvalService).approve(10L, "同意", 1L);

        mockMvc.perform(post("/api/v1/admin/approvals/10/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"同意\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("AC-92 复核单已处理：409")
    void alreadyReviewed_conflict() throws Exception {
        doThrow(new ApiException(ErrorCode.CONFLICT, "复核单已处理，不能重复复核"))
                .when(approvalService).approve(10L, "同意", 1L);

        mockMvc.perform(post("/api/v1/admin/approvals/10/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"同意\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }
}
