package com.xjy.data.controller;

import com.xjy.data.model.PredictionVO;
import com.xjy.data.prediction.PredictionService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T306：需求预测查询接口契约测试（AC-98）。
 * 依据：plan.md#3.2 /api/v1/analysis/prediction；spec.md#REQ-72、AC-98。
 */
class PredictionControllerTest {

    private final PredictionService predictionService = mock(PredictionService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new PredictionController(predictionService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-98 预测查询：返回预测值/趋势方向/增长提示/MAPE/模型版本/生成时间")
    void ac98_predictionContract() throws Exception {
        when(predictionService.predict(eq("QUARTER"), eq("南京"), eq("互联网"), eq("SOFTWARE")))
                .thenReturn(new PredictionVO("QUARTER", "2027Q1", 23.4, "UP",
                        "预计下一季度月均岗位需求较最新月增长 5.0%", 6.8, true,
                        "回测 MAPE 6.8% 达标（≤20%）", "stat-ts-v1",
                        LocalDateTime.of(2026, 11, 28, 10, 30)));

        mockMvc.perform(get("/api/v1/analysis/prediction")
                        .param("horizon", "QUARTER")
                        .param("region", "南京")
                        .param("industry", "互联网")
                        .param("jobFamily", "SOFTWARE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.periodType").value("QUARTER"))
                .andExpect(jsonPath("$.data.targetPeriod").value("2027Q1"))
                .andExpect(jsonPath("$.data.predictedValue").value(23.4))
                .andExpect(jsonPath("$.data.trendDirection").value("UP"))
                .andExpect(jsonPath("$.data.growthHint").isNotEmpty())
                .andExpect(jsonPath("$.data.mape").value(6.8))
                .andExpect(jsonPath("$.data.modelVersion").value("stat-ts-v1"))
                .andExpect(jsonPath("$.data.generatedAt").isNotEmpty());
    }

    @Test
    @DisplayName("AC-98 数据不足：显式 400，不返回伪造预测值")
    void ac98_insufficientData400() throws Exception {
        when(predictionService.predict(eq("QUARTER"), any(), any(), any()))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID,
                        "数据不足：至少需要 8 个月的有效职位数据"));

        mockMvc.perform(get("/api/v1/analysis/prediction").param("horizon", "QUARTER"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("数据不足")));
    }

    @Test
    @DisplayName("AC-98 ai-service 不可用：显式 503")
    void ac98_aiUnavailable503() throws Exception {
        when(predictionService.predict(eq("YEAR"), any(), any(), any()))
                .thenThrow(new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                        "ai-service 预测调用失败：HTTP 503"));

        mockMvc.perform(get("/api/v1/analysis/prediction").param("horizon", "YEAR"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }
}
