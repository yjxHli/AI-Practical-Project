package com.xjy.ai.controller;

import com.xjy.ai.model.PredictionRequest;
import com.xjy.ai.model.PredictionVO;
import com.xjy.ai.prediction.PredictionModelService;
import com.xjy.ai.service.PredictionAiService;
import com.xjy.ai.service.PredictYearsService;
import com.xjy.ai.service.PreMappingService;
import com.xjy.ai.service.SuggestionEstimateService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T304：ai-service 需求预测内部接口契约测试（AC-98）。
 * 预测值/趋势/增长提示来自外部大模型；回测 MAPE 由统计时序模型计算。
 * 依据：plan.md#3.2 /internal/ai/predict-demand；spec.md#REQ-72、AC-98。
 */
class InternalAiPredictionTest {

    private static final String SERIES =
            "[10,12,11,13,15,14,16,18,17,19,21,20]";

    private final PredictionAiService predictionAiService = mock(PredictionAiService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-28T02:30:00Z"),
                ZoneId.of("Asia/Shanghai"));
        PredictionModelService predictionModelService = new PredictionModelService(clock);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new InternalAiController(mock(PreMappingService.class),
                                predictionAiService,
                                new PredictYearsService(predictionModelService),
                                new SuggestionEstimateService(),
                                mock(com.xjy.ai.service.ImportAnalysisAiService.class),
                                mock(com.xjy.ai.service.SkillTagMappingService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-98 需求预测接口：返回外部大模型预测值/趋势/增长提示与统计回测 MAPE")
    void ac98_predictDemandContract() throws Exception {
        when(predictionAiService.predict(any(PredictionRequest.class)))
                .thenReturn(new PredictionVO("QUARTER", 25.5, "升",
                        "预计下一季度月均岗位需求增长 6.2%", 8.2, true,
                        "统计回测 MAPE 8.2% 达标（≤20%）", "llm-deepseek",
                        LocalDateTime.of(2026, 11, 28, 10, 30)));

        mockMvc.perform(post("/internal/ai/predict-demand")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"series\":" + SERIES + ",\"horizon\":\"QUARTER\","
                                + "\"filters\":{\"city\":\"南京\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.horizon").value("QUARTER"))
                .andExpect(jsonPath("$.predictedValue").value(25.5))
                .andExpect(jsonPath("$.trendDirection").value("升"))
                .andExpect(jsonPath("$.growthHint").isNotEmpty())
                .andExpect(jsonPath("$.backtestMape").value(8.2))
                .andExpect(jsonPath("$.mapeWithinThreshold").value(true))
                .andExpect(jsonPath("$.modelVersion").value("llm-deepseek"))
                .andExpect(jsonPath("$.generatedAt").isNotEmpty());
    }

    @Test
    @DisplayName("AC-98 样本不足：显式 400 数据不足，不返回伪造预测值")
    void ac98_insufficientSample400() throws Exception {
        when(predictionAiService.predict(any(PredictionRequest.class)))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID,
                        "数据不足：至少需要 8 个月的历史岗位需求数据，实际 3 个月"));

        mockMvc.perform(post("/internal/ai/predict-demand")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"series\":[10,20,30],\"horizon\":\"QUARTER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("数据不足")));
    }

    @Test
    @DisplayName("AC-98 预测周期非法：显式 400")
    void ac98_invalidHorizon400() throws Exception {
        when(predictionAiService.predict(any(PredictionRequest.class)))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID,
                        "预测周期非法：仅支持 QUARTER/YEAR，实际=MONTH"));

        mockMvc.perform(post("/internal/ai/predict-demand")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"series\":" + SERIES + ",\"horizon\":\"MONTH\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }

    @Test
    @DisplayName("AC-98 模型不可用：显式 503，不返回伪造预测值")
    void ac98_modelUnavailable503() throws Exception {
        when(predictionAiService.predict(any(PredictionRequest.class)))
                .thenThrow(new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                        "未配置可用的 AI 模型，无法执行人才需求预测"));

        mockMvc.perform(post("/internal/ai/predict-demand")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"series\":" + SERIES + ",\"horizon\":\"QUARTER\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }

    @Test
    @DisplayName("AC-35 预测年份接口：返回下一周期合计值，available=true")
    void ac35_predictYearsContract() throws Exception {
        mockMvc.perform(post("/internal/ai/predict-years")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"series\":" + SERIES + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.value").isNumber())
                .andExpect(jsonPath("$.note").isNotEmpty());
    }

    @Test
    @DisplayName("AC-35/UH-13 预测序列缺失：显式 400 数据不足，不伪造年份值")
    void ac35_predictYearsEmptySeries400() throws Exception {
        mockMvc.perform(post("/internal/ai/predict-years")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"series\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"))
                .andExpect(jsonPath("$.message",
                        org.hamcrest.Matchers.containsString("数据不足")));
    }
}
