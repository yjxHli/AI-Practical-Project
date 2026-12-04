package com.xjy.data.prediction;

import com.xjy.data.client.AiClient;
import com.xjy.data.mapper.JobRecordMapper;
import com.xjy.data.mapper.PredictionResultMapper;
import com.xjy.data.model.AiPredictionResponse;
import com.xjy.data.model.PredictionRequest;
import com.xjy.data.model.PredictionResult;
import com.xjy.data.model.PredictionVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * T306：需求预测服务测试（AC-98）。
 * 依据：spec.md#REQ-72、AC-98（v2.22）；plan.md#3.2 /analysis/prediction、#1.4 AD-18；db-design.md#TABLE-46、H-18。
 */
class PredictionServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 28, 10, 30);

    private final JobRecordMapper jobRecordMapper = mock(JobRecordMapper.class);
    private final AiClient aiClient = mock(AiClient.class);
    private final PredictionResultMapper predictionResultMapper = mock(PredictionResultMapper.class);
    private PredictionService service;

    @BeforeEach
    void setUp() {
        service = new PredictionService(jobRecordMapper, aiClient, predictionResultMapper,
                Clock.fixed(Instant.parse("2026-11-28T02:30:00Z"), ZoneId.of("Asia/Shanghai")));
    }

    @Test
    @DisplayName("AC-98 预测：按有效职位月度聚合调用 ai-service，结果与模型版本/生成时间落库")
    void ac98_predictCallsAiAndPersists() {
        when(jobRecordMapper.findMonthlyDemand("南京", "互联网", "SOFTWARE"))
                .thenReturn(months("2026-01", 12));
        when(aiClient.predictDemand(any(PredictionRequest.class))).thenReturn(aiResponse());

        PredictionVO result = service.predict("QUARTER", "南京", "互联网", "SOFTWARE");

        assertThat(result.periodType()).isEqualTo("QUARTER");
        assertThat(result.targetPeriod()).isEqualTo("2027Q1");
        assertThat(result.predictedValue()).isEqualTo(23.4);
        assertThat(result.trendDirection()).isEqualTo("UP");
        assertThat(result.mape()).isEqualTo(6.8);
        assertThat(result.modelVersion()).isEqualTo("stat-ts-v1");
        assertThat(result.generatedAt()).isEqualTo(NOW);

        ArgumentCaptor<PredictionResult> captor = ArgumentCaptor.forClass(PredictionResult.class);
        verify(predictionResultMapper).insert(captor.capture());
        PredictionResult persisted = captor.getValue();
        assertThat(persisted.getModelType()).isEqualTo("COMBINED");
        assertThat(persisted.getPeriodType()).isEqualTo("QUARTER");
        assertThat(persisted.getTargetPeriod()).isEqualTo("2027Q1");
        assertThat(persisted.getRegion()).isEqualTo("南京");
        assertThat(persisted.getIndustry()).isEqualTo("互联网");
        assertThat(persisted.getJobFamily()).isEqualTo("SOFTWARE");
        assertThat(persisted.getPredictedValue()).isEqualTo(23.4);
        assertThat(persisted.getTrendDirection()).isEqualTo("UP");
        assertThat(persisted.getSamplePeriods()).isEqualTo(12);
        assertThat(persisted.getModelVersion()).isEqualTo("stat-ts-v1");
        assertThat(persisted.getGeneratedAt()).isEqualTo(NOW);

        ArgumentCaptor<PredictionRequest> request = ArgumentCaptor.forClass(PredictionRequest.class);
        verify(aiClient).predictDemand(request.capture());
        assertThat(request.getValue().series()).hasSize(12);
        assertThat(request.getValue().horizon()).isEqualTo("QUARTER");
        assertThat(request.getValue().filters()).containsEntry("region", "南京")
                .containsEntry("industry", "互联网").containsEntry("jobFamily", "SOFTWARE");
    }

    @Test
    @DisplayName("AC-98 月度样本不足 8 期：显式“数据不足”，不调模型、不落库")
    void ac98_insufficientMonthsExplicit() {
        when(jobRecordMapper.findMonthlyDemand(null, null, null)).thenReturn(months("2026-06", 5));

        assertThatThrownBy(() -> service.predict("QUARTER", null, null, null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
                    assertThat(ex.getMessage()).contains("数据不足");
                });

        verifyNoInteractions(aiClient);
        verify(predictionResultMapper, never()).insert(any(PredictionResult.class));
    }

    @Test
    @DisplayName("AC-98 ai-service 不可用：显式 503，不降级为空值或历史结果")
    void ac98_aiUnavailableExplicit503() {
        when(jobRecordMapper.findMonthlyDemand(null, null, null)).thenReturn(months("2026-01", 12));
        FeignException unavailable = mock(FeignException.class);
        when(unavailable.status()).thenReturn(503);
        when(aiClient.predictDemand(any(PredictionRequest.class))).thenThrow(unavailable);

        assertThatThrownBy(() -> service.predict("YEAR", null, null, null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
                    assertThat(ex.getMessage()).contains("ai-service");
                });

        verify(predictionResultMapper, never()).insert(any(PredictionResult.class));
    }

    @Test
    @DisplayName("AC-98 模型侧数据不足（400）：透传为显式“数据不足”，不落库假结果")
    void ac98_aiBadRequestDataInsufficient() {
        when(jobRecordMapper.findMonthlyDemand(null, null, null)).thenReturn(months("2026-01", 12));
        FeignException badRequest = mock(FeignException.class);
        when(badRequest.status()).thenReturn(400);
        when(aiClient.predictDemand(any(PredictionRequest.class))).thenThrow(badRequest);

        assertThatThrownBy(() -> service.predict("QUARTER", null, null, null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
                    assertThat(ex.getMessage()).contains("数据不足");
                });

        verify(predictionResultMapper, never()).insert(any(PredictionResult.class));
    }

    @Test
    @DisplayName("AC-98 预测周期非法：显式 400，不查询不落库")
    void ac98_invalidHorizonRejected() {
        assertThatThrownBy(() -> service.predict("MONTH", null, null, null))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));

        verifyNoInteractions(jobRecordMapper, aiClient);
    }

    private static List<JobRecordMapper.MonthlyDemand> months(String startMonth, int size) {
        List<JobRecordMapper.MonthlyDemand> rows = new ArrayList<>();
        java.time.YearMonth month = java.time.YearMonth.parse(startMonth);
        for (int i = 0; i < size; i++) {
            rows.add(new JobRecordMapper.MonthlyDemand(month.toString(), 10L + i));
            month = month.plusMonths(1);
        }
        return rows;
    }

    private static AiPredictionResponse aiResponse() {
        return new AiPredictionResponse("QUARTER", 23.4, "升",
                "预计下一季度月均岗位需求较最新月增长 5.0%", 6.8, true,
                "回测 MAPE 6.8% 达标（≤20%）", "stat-ts-v1", NOW);
    }
}
