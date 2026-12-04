package com.xjy.ai.controller;

import com.xjy.ai.model.ModelConnectionTestVO;
import com.xjy.ai.service.ModelConnectivityService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 模型连通性测试接口契约（REQ-67）。
 * 成功返回耗时与信息；模型不存在显式 404。
 */
class ModelConnectivityControllerTest {

    private final ModelConnectivityService service = mock(ModelConnectivityService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ModelConnectivityController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    @DisplayName("REQ-67 测试连通性：返回成功标记、耗时与模型响应摘要")
    void testConnection_returnsResult() throws Exception {
        when(service.test(1L)).thenReturn(
                new ModelConnectionTestVO(1L, true, 120L, "连接成功，模型响应：OK"));

        mockMvc.perform(post("/api/v1/admin/models/1/test-connection"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.success").value(true))
                .andExpect(jsonPath("$.data.latencyMs").value(120))
                .andExpect(jsonPath("$.data.message").value("连接成功，模型响应：OK"));
    }

    @Test
    @DisplayName("REQ-67 模型不存在：显式 404")
    void testConnection_modelNotFound() throws Exception {
        when(service.test(9L)).thenThrow(new ApiException(ErrorCode.NOT_FOUND, "模型不存在：9"));

        mockMvc.perform(post("/api/v1/admin/models/9/test-connection"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("模型不存在：9"));
    }
}
