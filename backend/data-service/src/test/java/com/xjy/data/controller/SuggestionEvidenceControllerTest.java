package com.xjy.data.controller;

import com.xjy.data.model.EvidenceVO;
import com.xjy.data.service.SuggestionEvidenceService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T215：建议依据接口契约测试（AC-48）。
 * Implements: spec.md#REQ-48、AC-48；plan.md#3.2 `/suggestions/{id}/evidence`。
 */
@DisplayName("建议依据 API（REQ-48/AC-48）")
class SuggestionEvidenceControllerTest {

    private SuggestionEvidenceService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(SuggestionEvidenceService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new SuggestionEvidenceController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-48 GET 依据返回说明/数据标签/置信度")
    void ac48_evidenceContract() throws Exception {
        when(service.evidence(1L)).thenReturn(new EvidenceVO("ADJ-20261130-001",
                "新增技能点：Java", List.of("岗位技能需求：Java", "课程未覆盖"),
                List.of("Java"), new BigDecimal("80.00")));

        mockMvc.perform(get("/api/v1/suggestions/1/evidence"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.adjNo").value("ADJ-20261130-001"))
                .andExpect(jsonPath("$.data.accordingTo.length()").value(2))
                .andExpect(jsonPath("$.data.dataTags[0]").value("Java"))
                .andExpect(jsonPath("$.data.confidence").value(80.00));
    }

    @Test
    @DisplayName("AC-48 建议不存在：404")
    void ac48_missingIs404() throws Exception {
        when(service.evidence(9L)).thenThrow(
                new ApiException(ErrorCode.NOT_FOUND, "建议不存在: 9"));

        mockMvc.perform(get("/api/v1/suggestions/9/evidence"))
                .andExpect(status().isNotFound());
    }
}
