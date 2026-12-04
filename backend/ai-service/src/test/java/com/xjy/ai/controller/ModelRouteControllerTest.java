package com.xjy.ai.controller;

import com.xjy.ai.model.RoutePolicyCommand;
import com.xjy.ai.model.RoutePolicyVO;
import com.xjy.ai.service.ModelRouteService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 模型路由策略 API 契约测试（T112）。
 * Implements: plan.md#3.2 /api/v1/admin/models/route-policy；spec.md#REQ-68、AC-70。
 */
class ModelRouteControllerTest {

    private static final String POLICY_JSON = """
            {"primaryModelId":1,"backupModelId":2,"consecutiveFailures":3,
             "timeoutMillis":3000,"errorRatePct":60,"enabled":true}
            """;

    private final ModelRouteService modelRouteService = mock(ModelRouteService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ModelRouteController(modelRouteService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    @DisplayName("REQ-68 GET route-policy：返回主备配置、触发条件与当前生效模型")
    void req68_getRoutePolicy() throws Exception {
        when(modelRouteService.currentPolicy()).thenReturn(new RoutePolicyVO(
                1L, 2L, 3, 3000L, 60, true, 1L));

        mockMvc.perform(get("/api/v1/admin/models/route-policy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.primaryModelId").value(1))
                .andExpect(jsonPath("$.data.backupModelId").value(2))
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.activeModelId").value(1));
    }

    @Test
    @DisplayName("REQ-68 PUT route-policy：主备与触发条件保存成功")
    void req68_putRoutePolicy() throws Exception {
        when(modelRouteService.putPolicy(any(RoutePolicyCommand.class)))
                .thenReturn(new RoutePolicyVO(1L, 2L, 3, 3000L, 60, true, 1L));

        mockMvc.perform(put("/api/v1/admin/models/route-policy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(POLICY_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.primaryModelId").value(1));
    }

    @Test
    @DisplayName("REQ-68 PUT route-policy：非法策略显式 400")
    void req68_putInvalidPolicy() throws Exception {
        when(modelRouteService.putPolicy(any(RoutePolicyCommand.class)))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "主模型与备用模型不能相同"));

        mockMvc.perform(put("/api/v1/admin/models/route-policy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(POLICY_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }
}
