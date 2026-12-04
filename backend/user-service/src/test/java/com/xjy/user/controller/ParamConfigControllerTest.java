package com.xjy.user.controller;

import com.xjy.context.UserContext;
import com.xjy.user.model.ApprovalSubmittedVO;
import com.xjy.user.model.ParamVO;
import com.xjy.user.security.ApprovalOperationType;
import com.xjy.user.security.PermissionChecker;
import com.xjy.user.service.ApprovalService;
import com.xjy.user.service.ParamConfigService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T300：参数配置 API 契约测试（AC-75、AC-92）。
 * 依据：plan.md#3.2 /api/v1/admin/params；spec.md#REQ-63、REQ-74、AC-75、AC-92。
 */
class ParamConfigControllerTest {

    private final ParamConfigService paramConfigService = mock(ParamConfigService.class);
    private final ApprovalService approvalService = mock(ApprovalService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ParamConfigController(paramConfigService, approvalService,
                    new PermissionChecker()))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @BeforeEach
    void loginAsSysAdmin() {
        UserContext.set(new UserContext.CurrentUser(1L, List.of("系统管理员"),
                List.of("参数配置"), "ALL"));
    }

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    @DisplayName("AC-75 参数列表：返回 Nacos 配置项 key/value/说明")
    void ac75_listParams() throws Exception {
        when(paramConfigService.list()).thenReturn(List.of(
                new ParamVO("import.match.timeoutMinutes", "30", "匹配超时分钟数")));

        mockMvc.perform(get("/api/v1/admin/params"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data[0].key").value("import.match.timeoutMinutes"))
                .andExpect(jsonPath("$.data[0].value").value("30"))
                .andExpect(jsonPath("$.data[0].description").value("匹配超时分钟数"));
    }

    @Test
    @DisplayName("AC-92 参数变更：提交复核单，不直接发布 Nacos")
    void ac92_submitParamChangeCreatesApproval() throws Exception {
        when(paramConfigService.updatePayload(eq("import.match.timeoutMinutes"), eq("45"), isNull()))
                .thenReturn(Map.of("key", "import.match.timeoutMinutes", "value", "45"));
        when(approvalService.submit(eq(ApprovalOperationType.PARAM_CONFIG), anyMap(), eq(1L)))
                .thenReturn(new ApprovalSubmittedVO(10L));

        mockMvc.perform(put("/api/v1/admin/params/import.match.timeoutMinutes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"45\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalId").value(10));

        verify(approvalService).submit(eq(ApprovalOperationType.PARAM_CONFIG), anyMap(), eq(1L));
    }

    @Test
    @DisplayName("AC-75 无参数配置权限点：403 拒绝且不生成复核单")
    void ac75_withoutPermissionForbidden() throws Exception {
        UserContext.set(new UserContext.CurrentUser(3L, List.of("教师"),
                List.of("资源下载"), "READONLY"));

        mockMvc.perform(get("/api/v1/admin/params"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(paramConfigService, approvalService);
    }
}
