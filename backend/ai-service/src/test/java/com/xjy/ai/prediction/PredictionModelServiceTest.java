package com.xjy.ai.prediction;

import com.xjy.ai.model.PredictionRequest;
import com.xjy.ai.model.PredictionVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * T304：统计时序预测模型测试（AC-98）。
 * 依据：spec.md#REQ-72、AC-98（v2.22）；plan.md#1.4 AD-18。
 * 纯计算，无外部模型依赖。
 */
class PredictionModelServiceTest {

    private static final List<Double> RISING = List.of(
            10.0, 12.0, 11.0, 13.0, 15.0, 14.0, 16.0, 18.0, 17.0, 19.0, 21.0, 20.0);
    private static final List<Double> NOISY = List.of(
            10.0, 100.0, 10.0, 100.0, 10.0, 100.0, 10.0, 100.0, 10.0, 100.0, 10.0, 100.0);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 28, 10, 30);

    private PredictionModelService service;

    @BeforeEach
    void setUp() {
        service = new PredictionModelService(Clock.fixed(Instant.parse("2026-11-28T02:30:00Z"),
                ZoneId.of("Asia/Shanghai")));
    }

    @Test
    @DisplayName("AC-98 移动平均：窗口 3 的下一期预测为最近 3 期均值")
    void ac98_movingAverage() {
        assertThat(service.movingAverage(List.of(10.0, 20.0, 30.0), 3, 1))
                .containsExactly(20.0);
        List<Double> twoSteps = service.movingAverage(List.of(10.0, 20.0, 30.0), 3, 2);
        assertThat(twoSteps.get(0)).isEqualTo(20.0);
        assertThat(twoSteps.get(1)).isCloseTo(23.3333, within(0.001));
    }

    @Test
    @DisplayName("AC-98 指数平滑：alpha=0.5 时下一期预测为 22.5")
    void ac98_exponentialSmoothing() {
        assertThat(service.exponentialSmoothing(List.of(10.0, 20.0, 30.0), 0.5, 1))
                .containsExactly(22.5);
    }

    @Test
    @DisplayName("AC-98 线性回归：等差序列下一期为 40")
    void ac98_linearRegression() {
        assertThat(service.linearRegression(List.of(10.0, 20.0, 30.0), 1))
                .containsExactly(40.0);
    }

    @Test
    @DisplayName("AC-98 三方法组合：上升样本输出下一季度/下一年预测值、趋势方向与增长提示")
    void ac98_combinedRisingSeries() {
        PredictionVO quarter = service.predict(request("QUARTER"));
        PredictionVO year = service.predict(request("YEAR"));

        assertThat(quarter.horizon()).isEqualTo("QUARTER");
        assertThat(quarter.predictedValue()).isGreaterThan(20.0);
        assertThat(quarter.trendDirection()).isEqualTo("升");
        assertThat(quarter.growthHint()).contains("下一季度").contains("增长");
        assertThat(year.horizon()).isEqualTo("YEAR");
        assertThat(year.predictedValue()).isGreaterThan(0.0);
        assertThat(year.growthHint()).contains("下一年");
        assertThat(quarter.modelVersion()).isEqualTo("stat-ts-v1");
        assertThat(quarter.generatedAt()).isEqualTo(NOW);
        assertThat(quarter.backtestMape()).isBetween(0.0, 20.0);
        assertThat(quarter.mapeWithinThreshold()).isTrue();
        assertThat(quarter.mapeNote()).contains("达标");
    }

    @Test
    @DisplayName("AC-98 回测 MAPE 超 20%：显式标注未达标，不隐藏")
    void ac98_mapeOverThresholdMarked() {
        PredictionVO result = service.predict(new PredictionRequest(NOISY, "QUARTER", Map.of()));

        assertThat(result.backtestMape()).isGreaterThan(20.0);
        assertThat(result.mapeWithinThreshold()).isFalse();
        assertThat(result.mapeNote()).contains("未达标");
    }

    @Test
    @DisplayName("AC-98 样本不足：显式“数据不足”，不伪造预测")
    void ac98_insufficientSample() {
        assertThatThrownBy(() -> service.predict(
                new PredictionRequest(List.of(10.0, 20.0, 30.0), "QUARTER", Map.of())))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
                    assertThat(ex.getMessage()).contains("数据不足");
                });
    }

    @Test
    @DisplayName("AC-98 预测周期非法：显式 400")
    void ac98_invalidHorizonRejected() {
        assertThatThrownBy(() -> service.predict(new PredictionRequest(RISING, "MONTH", Map.of())))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    private static PredictionRequest request(String horizon) {
        return new PredictionRequest(RISING, horizon, Map.of("city", "南京"));
    }
}
