package com.xjy.ai.prediction;

import com.xjy.ai.model.PredictionRequest;
import com.xjy.ai.model.PredictionVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 统计时序人才需求预测（移动平均 / 指数平滑 / 线性回归组合），纯本地计算，无外部模型依赖。
 * 回测 MAPE ≤20% 为达标；超阈值显式标注未达标；样本不足显式“数据不足”不伪造（INV-07）。
 * Implements: spec.md#REQ-72、AC-98；plan.md#1.4 AD-18。
 */
@Service
public class PredictionModelService {

    static final int MIN_SAMPLE_MONTHS = 8;
    static final int MA_WINDOW = 3;
    static final double ES_ALPHA = 0.5;
    static final int BACKTEST_MIN_TRAIN = 6;
    public static final double MAPE_THRESHOLD = 20.0;
    static final String MODEL_VERSION = "stat-ts-v1";
    private static final double TREND_FLAT_BAND = 0.01;

    private final Clock clock;

    public PredictionModelService(Clock clock) {
        this.clock = clock;
    }

    /** 移动平均：以最近 window 期均值滚动外推 steps 期。 */
    public List<Double> movingAverage(List<Double> series, int window, int steps) {
        if (series == null || series.isEmpty() || window < 1 || steps < 1) {
            throw new IllegalArgumentException("移动平均参数非法");
        }
        int effective = Math.min(window, series.size());
        List<Double> rolling = new ArrayList<>(
                series.subList(series.size() - effective, series.size()));
        List<Double> forecast = new ArrayList<>(steps);
        for (int i = 0; i < steps; i++) {
            double mean = rolling.stream().mapToDouble(Double::doubleValue).average()
                    .orElseThrow();
            forecast.add(mean);
            rolling.add(mean);
            if (rolling.size() > window) {
                rolling.remove(0);
            }
        }
        return forecast;
    }

    /** 指数平滑：初值为首期，level = alpha*x + (1-alpha)*level，外推 steps 期。 */
    public List<Double> exponentialSmoothing(List<Double> series, double alpha, int steps) {
        if (series == null || series.isEmpty() || alpha <= 0 || alpha > 1 || steps < 1) {
            throw new IllegalArgumentException("指数平滑参数非法");
        }
        double level = series.get(0);
        for (int i = 1; i < series.size(); i++) {
            level = alpha * series.get(i) + (1 - alpha) * level;
        }
        List<Double> forecast = new ArrayList<>(steps);
        for (int i = 0; i < steps; i++) {
            forecast.add(level);
        }
        return forecast;
    }

    /** 线性回归：以月份序号为自变量外推 steps 期。 */
    public List<Double> linearRegression(List<Double> series, int steps) {
        if (series == null || series.size() < 2 || steps < 1) {
            throw new IllegalArgumentException("线性回归样本不足");
        }
        int n = series.size();
        double sumX = 0;
        double sumY = 0;
        double sumXY = 0;
        double sumXX = 0;
        for (int i = 0; i < n; i++) {
            double x = i + 1;
            double y = series.get(i);
            sumX += x;
            sumY += y;
            sumXY += x * y;
            sumXX += x * x;
        }
        double denominator = n * sumXX - sumX * sumX;
        if (denominator == 0) {
            throw new IllegalArgumentException("线性回归样本无方差");
        }
        double slope = (n * sumXY - sumX * sumY) / denominator;
        double intercept = (sumY - slope * sumX) / n;
        List<Double> forecast = new ArrayList<>(steps);
        for (int i = 1; i <= steps; i++) {
            forecast.add(intercept + slope * (n + i));
        }
        return forecast;
    }

    /** 组合预测：三方法逐步取均值，按周期聚合为下一季度/下一年预测值，并给出趋势与回测。 */
    public PredictionVO predict(PredictionRequest request) {
        List<Double> series = requireSeries(request);
        String horizon = requireHorizon(request.horizon());
        int steps = "QUARTER".equals(horizon) ? 3 : 12;

        List<Double> ma = movingAverage(series, MA_WINDOW, steps);
        List<Double> es = exponentialSmoothing(series, ES_ALPHA, steps);
        List<Double> lr = linearRegression(series, steps);
        double predicted = 0;
        for (int i = 0; i < steps; i++) {
            predicted += (ma.get(i) + es.get(i) + lr.get(i)) / 3.0;
        }
        predicted = predicted / steps;

        double backtestMape = backtestMape(series);
        boolean qualified = backtestMape <= MAPE_THRESHOLD;
        String horizonLabel = "QUARTER".equals(horizon) ? "下一季度" : "下一年";
        double last = series.get(series.size() - 1);
        double growth = last == 0 ? 0 : (predicted - last) / last;
        String direction;
        if (growth > TREND_FLAT_BAND) {
            direction = "升";
        } else if (growth < -TREND_FLAT_BAND) {
            direction = "降";
        } else {
            direction = "平";
        }
        String growthHint = String.format(Locale.ROOT,
                "预计%s月均岗位需求较最新月%s %.1f%%", horizonLabel,
                "平".equals(direction) ? "基本持平" : ("升".equals(direction) ? "增长" : "下降"),
                Math.abs(growth) * 100);
        String mapeNote = qualified
                ? String.format(Locale.ROOT, "回测 MAPE %.1f%% 达标（≤20%%）", backtestMape)
                : String.format(Locale.ROOT, "回测 MAPE %.1f%% 未达标（>20%%）", backtestMape);

        return new PredictionVO(horizon, round(predicted), direction, growthHint,
                round(backtestMape), qualified, mapeNote, MODEL_VERSION,
                LocalDateTime.now(clock));
    }

    public static List<Double> requireSeries(PredictionRequest request) {
        if (request == null || request.series() == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "数据不足：需要历史月度岗位需求序列");
        }
        List<Double> series = request.series();
        if (series.size() < MIN_SAMPLE_MONTHS) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "数据不足：至少需要 "
                    + MIN_SAMPLE_MONTHS + " 个月的历史岗位需求数据，实际 " + series.size() + " 个月");
        }
        if (series.stream().anyMatch(value -> value == null)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "数据不足：历史序列存在空值");
        }
        return series;
    }

    public static String requireHorizon(String horizon) {
        String normalized = horizon == null ? "" : horizon.trim().toUpperCase(Locale.ROOT);
        if (!"QUARTER".equals(normalized) && !"YEAR".equals(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "预测周期非法：仅支持 QUARTER/YEAR，实际=" + horizon);
        }
        return normalized;
    }

    /** 滚动回测：从第 6 期起逐期用训练段预测下一期，计算 MAPE。 */
    public double backtestMape(List<Double> series) {
        double errorSum = 0;
        int count = 0;
        for (int end = BACKTEST_MIN_TRAIN; end < series.size(); end++) {
            List<Double> train = series.subList(0, end);
            double forecast = (movingAverage(train, MA_WINDOW, 1).get(0)
                    + exponentialSmoothing(train, ES_ALPHA, 1).get(0)
                    + linearRegression(train, 1).get(0)) / 3.0;
            double actual = series.get(end);
            if (actual == 0) {
                continue;
            }
            errorSum += Math.abs(actual - forecast) / Math.abs(actual);
            count++;
        }
        if (count == 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "数据不足：无法完成回测");
        }
        return errorSum / count * 100;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
