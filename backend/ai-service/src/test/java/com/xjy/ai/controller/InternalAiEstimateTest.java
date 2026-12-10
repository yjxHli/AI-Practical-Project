package com.xjy.ai.controller;

import com.xjy.ai.service.SuggestionEstimateService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T205：建议生成预估内部契约测试（AC-24）。
 * 样本量×建议范围估算条数与耗时；样本 0 显式 0；非法范围 400。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/internal/ai/estimate`。
 */
@DisplayName("内部 AI 建议预估（REQ-19/AC-24）")
class InternalAiEstimateTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new InternalAiController(mock(com.xjy.ai.service.PreMappingService.class),
                        mock(com.xjy.ai.service.PredictionAiService.class),
                        mock(com.xjy.ai.service.PredictYearsService.class),
                        new SuggestionEstimateService(),
                        mock(com.xjy.ai.service.ImportAnalysisAiService.class),
                        mock(com.xjy.ai.service.SkillTagMappingService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-24 预估：每 50 条样本/范围 1 条，耗时=max(5,条数×2)")
    void ac24_estimatesCountAndDuration() throws Exception {
        mockMvc.perform(post("/internal/ai/estimate")
                        .contentType("application/json")
                        .content("{\"sampleSize\":120,\"scopes\":[\"DIRECTION\",\"COURSE_CONTENT\",\"SKILL_POINT\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimatedCount").value(9))
                .andExpect(jsonPath("$.estimatedDurationSeconds").value(18))
                .andExpect(jsonPath("$.sampleSize").value(120));
    }

    @Test
    @DisplayName("AC-24 样本为 0：条数与耗时显式 0，不伪造")
    void ac24_zeroSampleYieldsZero() throws Exception {
        mockMvc.perform(post("/internal/ai/estimate")
                        .contentType("application/json")
                        .content("{\"sampleSize\":0,\"scopes\":[\"DIRECTION\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimatedCount").value(0))
                .andExpect(jsonPath("$.estimatedDurationSeconds").value(0))
                .andExpect(jsonPath("$.sampleSize").value(0));
    }

    @Test
    @DisplayName("AC-24 建议范围为空/非法：显式 400")
    void ac24_invalidScopesRejected() throws Exception {
        mockMvc.perform(post("/internal/ai/estimate")
                        .contentType("application/json")
                        .content("{\"sampleSize\":10,\"scopes\":[]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/internal/ai/estimate")
                        .contentType("application/json")
                        .content("{\"sampleSize\":10,\"scopes\":[\"OTHER\"]}"))
                .andExpect(status().isBadRequest());
    }
}
