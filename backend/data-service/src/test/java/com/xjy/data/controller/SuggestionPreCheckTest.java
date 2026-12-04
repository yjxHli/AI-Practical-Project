package com.xjy.data.controller;

import com.xjy.data.model.EstimateVO;
import com.xjy.data.service.SuggestionPreCheckService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T205：建议生成前预估 API 契约测试（AC-24）。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/api/v1/suggestions/pre-check`。
 */
@DisplayName("建议生成预检 API（REQ-19/AC-24）")
class SuggestionPreCheckTest {

    private SuggestionPreCheckService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(SuggestionPreCheckService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new SuggestionPreCheckController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static final String VALID_BODY = "{\"academicYear\":\"2025-2026\",\"versionNo\":\"V1\","
            + "\"periodType\":\"QUARTER\",\"periodValue\":\"2026Q3\","
            + "\"scopes\":[\"DIRECTION\",\"COURSE_CONTENT\",\"SKILL_POINT\"],\"remark\":\"补充\"}";

    @Test
    @DisplayName("AC-24 POST 预检返回预计条数/耗时/样本量")
    void ac24_preCheckReturnsEstimate() throws Exception {
        when(service.preCheck(any())).thenReturn(new EstimateVO(9, 18, 120));

        mockMvc.perform(post("/api/v1/suggestions/pre-check")
                        .contentType("application/json").content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.estimatedCount").value(9))
                .andExpect(jsonPath("$.data.estimatedDurationSeconds").value(18))
                .andExpect(jsonPath("$.data.sampleSize").value(120));
    }

    @Test
    @DisplayName("AC-24 参数非法：400")
    void ac24_invalidIsBadRequest() throws Exception {
        when(service.preCheck(any())).thenThrow(
                new ApiException(ErrorCode.PARAM_INVALID, "建议范围不能为空"));

        mockMvc.perform(post("/api/v1/suggestions/pre-check")
                        .contentType("application/json").content(VALID_BODY))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("AC-24 ai-service 不可用：503")
    void ac24_aiUnavailableIs503() throws Exception {
        when(service.preCheck(any())).thenThrow(
                new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "AI 预估服务不可用"));

        mockMvc.perform(post("/api/v1/suggestions/pre-check")
                        .contentType("application/json").content(VALID_BODY))
                .andExpect(status().isServiceUnavailable());
    }
}
