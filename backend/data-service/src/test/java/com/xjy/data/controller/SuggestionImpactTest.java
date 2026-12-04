package com.xjy.data.controller;

import com.xjy.data.model.ImpactVO;
import com.xjy.data.service.SuggestionImpactService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T219：调整影响评估接口契约测试（AC-50，方案 B）。
 * Implements: spec.md#REQ-50、AC-50；plan.md#3.2 `/suggestions/impact`。
 */
@DisplayName("调整影响评估 API（REQ-50/AC-50）")
class SuggestionImpactTest {

    private SuggestionImpactService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(SuggestionImpactService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new SuggestionImpactController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-50 GET 影响评估：数量与对齐度进度，学生/教师 null，汇总跳转 /reports")
    void ac50_impactContract() throws Exception {
        when(service.impact()).thenReturn(new ImpactVO(1L, "2026-2027", "V1", 10L, null, null,
                3L, new BigDecimal("60.0"), new BigDecimal("20.0"), "/reports"));

        mockMvc.perform(get("/api/v1/suggestions/impact"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.courseSystemId").value(1))
                .andExpect(jsonPath("$.data.affectedCourseCount").value(10))
                .andExpect(jsonPath("$.data.newResourceCount").value(3))
                .andExpect(jsonPath("$.data.skillPointAlignmentPercent").value(60.0))
                .andExpect(jsonPath("$.data.resourceCompletenessPercent").value(20.0))
                .andExpect(jsonPath("$.data.coveredStudentCount").value(nullValue()))
                .andExpect(jsonPath("$.data.participatingTeacherCount").value(nullValue()))
                .andExpect(jsonPath("$.data.summaryPath").value("/reports"));
    }

    @Test
    @DisplayName("UH-17 课程事实不可用：503")
    void uh17_unavailableIs503() throws Exception {
        when(service.impact()).thenThrow(
                new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "课程影响事实不可用"));

        mockMvc.perform(get("/api/v1/suggestions/impact"))
                .andExpect(status().isServiceUnavailable());
    }
}
