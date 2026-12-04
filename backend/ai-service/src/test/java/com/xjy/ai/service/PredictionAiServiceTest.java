package com.xjy.ai.service;

import com.xjy.ai.client.ModelCallException;
import com.xjy.ai.client.ModelHttpClient;
import com.xjy.ai.mapper.AiCallLogMapper;
import com.xjy.ai.model.AiCallLog;
import com.xjy.ai.model.AppliedModelConfig;
import com.xjy.ai.model.PredictionRequest;
import com.xjy.ai.model.PredictionVO;
import com.xjy.ai.mq.TaggingModelClient;
import com.xjy.ai.prediction.PredictionModelService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 人才需求预测外部大模型测试（REQ-72/AC-98，2026-12-02 用户裁决）。
 * 预测值/趋势/增长提示来自外部大模型；MAPE 由统计时序模型回测；模型不可用显式失败。
 */
class PredictionAiServiceTest {

    private static final List<Double> SERIES = List.of(
            10.0, 12.0, 11.0, 13.0, 15.0, 14.0, 16.0, 18.0);

    private final ModelRouteService modelRouteService = mock(ModelRouteService.class);
    private final ModelHttpClient modelHttpClient = mock(ModelHttpClient.class);
    private final QuotaGuard quotaGuard = mock(QuotaGuard.class);
    private final PredictionModelService predictionModelService = mock(PredictionModelService.class);
    private final ModelRuntimeRegistry runtimeRegistry = mock(ModelRuntimeRegistry.class);
    private final AiCallLogMapper aiCallLogMapper = mock(AiCallLogMapper.class);

    private PredictionAiService service;

    @BeforeEach
    void setUp() {
        service = new PredictionAiService(modelRouteService, modelHttpClient, quotaGuard,
                predictionModelService, runtimeRegistry, aiCallLogMapper,
                Clock.fixed(Instant.parse("2026-12-02T10:00:00Z"), ZoneId.of("Asia/Shanghai")));
    }

    @Test
    @DisplayName("AC-98 外部大模型预测：返回模型预测值/趋势/增长提示，统计回测 MAPE 达标")
    void predictsWithExternalModel() {
        when(modelRouteService.selectModel()).thenReturn(1L);
        when(modelHttpClient.predictDemand(eq(1L), anyList(), eq("QUARTER"), anyMap()))
                .thenReturn(new TaggingModelClient.CallResult<>(
                        new ModelHttpClient.DemandPrediction(25.5, "升", "预计下一季度增长 6.2%",
                                90.0), 120L));
        when(predictionModelService.backtestMape(anyList())).thenReturn(8.2);
        when(runtimeRegistry.find(1L)).thenReturn(
                new AppliedModelConfig(1L, "https://api.deepseek.com", "key",
                        "deepseek-chat", "API"));

        PredictionVO result = service.predict(new PredictionRequest(SERIES, "QUARTER",
                Map.of("region", "南京")));

        assertThat(result.predictedValue()).isEqualTo(25.5);
        assertThat(result.trendDirection()).isEqualTo("升");
        assertThat(result.growthHint()).contains("6.2%");
        assertThat(result.backtestMape()).isEqualTo(8.2);
        assertThat(result.mapeWithinThreshold()).isTrue();
        assertThat(result.modelVersion()).isEqualTo("llm-deepseek-chat");
        verify(quotaGuard).recordUsage(1L, 120L);
        verify(modelRouteService).recordResult(1L, true, 0L);
    }

    @Test
    @DisplayName("AC-98 模型不可用：显式 503，不返回统计伪造值")
    void modelUnavailableExplicitFailure() {
        when(modelRouteService.selectModel()).thenReturn(null);

        assertThatThrownBy(() -> service.predict(
                new PredictionRequest(SERIES, "QUARTER", Map.of())))
                .isInstanceOf(com.xjy.web.ApiException.class)
                .hasMessageContaining("未配置可用的 AI 模型");
        verify(modelHttpClient, never()).predictDemand(anyLong(), anyList(), any(), anyMap());
    }

    @Test
    @DisplayName("AC-98 模型调用失败：显式失败并记录失败路由结果")
    void modelCallFailureExplicit() {
        when(modelRouteService.selectModel()).thenReturn(1L);
        when(modelHttpClient.predictDemand(anyLong(), anyList(), any(), anyMap()))
                .thenThrow(new ModelCallException(ModelCallException.CODE_TIMEOUT,
                        "模型调用失败"));

        assertThatThrownBy(() -> service.predict(
                new PredictionRequest(SERIES, "QUARTER", Map.of())))
                .isInstanceOf(ModelCallException.class);
        verify(modelRouteService).recordResult(eq(1L), eq(false), anyLong());
        verify(aiCallLogMapper).insert(ArgumentMatchers.any(AiCallLog.class));
    }
}
