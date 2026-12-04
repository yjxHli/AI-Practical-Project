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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 人才需求预测：按有效职位口径聚合历史月度序列 → OpenFeign 调 ai-service 统计时序模型 →
 * 结果与模型版本/生成时间落 prediction_result；样本不足显式“数据不足”，模型不可用显式 503，不降级伪造。
 * Implements: spec.md#REQ-72、AC-98；plan.md#3.2 /analysis/prediction、#1.4 AD-18；db-design.md#TABLE-46、H-18。
 */
@Service
public class PredictionService {

    static final int MIN_SAMPLE_MONTHS = 8;
    private static final String MODEL_TYPE_COMBINED = "COMBINED";

    private final JobRecordMapper jobRecordMapper;
    private final AiClient aiClient;
    private final PredictionResultMapper predictionResultMapper;
    private final Clock clock;

    public PredictionService(JobRecordMapper jobRecordMapper, AiClient aiClient,
                             PredictionResultMapper predictionResultMapper, Clock clock) {
        this.jobRecordMapper = jobRecordMapper;
        this.aiClient = aiClient;
        this.predictionResultMapper = predictionResultMapper;
        this.clock = clock;
    }

    @Transactional
    public PredictionVO predict(String horizon, String region, String industry, String jobFamily) {
        String normalizedHorizon = requireHorizon(horizon);
        String normalizedRegion = trimToNull(region);
        String normalizedIndustry = trimToNull(industry);
        String normalizedJobFamily = trimToNull(jobFamily);

        List<JobRecordMapper.MonthlyDemand> monthly = jobRecordMapper.findMonthlyDemand(
                normalizedRegion, normalizedIndustry, normalizedJobFamily);
        if (monthly.size() < MIN_SAMPLE_MONTHS) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "数据不足：至少需要 " + MIN_SAMPLE_MONTHS
                    + " 个月的有效职位数据，实际 " + monthly.size() + " 个月");
        }
        List<Double> series = monthly.stream()
                .map(row -> (double) row.demand())
                .toList();
        Map<String, String> filters = new LinkedHashMap<>();
        putIfPresent(filters, "region", normalizedRegion);
        putIfPresent(filters, "industry", normalizedIndustry);
        putIfPresent(filters, "jobFamily", normalizedJobFamily);

        AiPredictionResponse response;
        try {
            response = aiClient.predictDemand(
                    new PredictionRequest(series, normalizedHorizon, filters));
        } catch (FeignException ex) {
            throw toApiException(ex, normalizedHorizon);
        }
        if (response == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "ai-service 预测返回空响应");
        }

        String targetPeriod = targetPeriod(monthly.get(monthly.size() - 1).month(),
                normalizedHorizon);
        LocalDateTime generatedAt = response.generatedAt() == null
                ? LocalDateTime.now(clock) : response.generatedAt();
        PredictionResult result = new PredictionResult(MODEL_TYPE_COMBINED, response.modelVersion(),
                normalizedHorizon, targetPeriod, normalizedRegion, normalizedIndustry,
                normalizedJobFamily, response.predictedValue(),
                trendDirection(response.trendDirection()), response.growthHint(),
                response.backtestMape(), series.size(), generatedAt);
        predictionResultMapper.insert(result);

        return new PredictionVO(normalizedHorizon, targetPeriod, response.predictedValue(),
                trendDirection(response.trendDirection()), response.growthHint(),
                response.backtestMape(), response.mapeWithinThreshold(), response.mapeNote(),
                response.modelVersion(), generatedAt);
    }

    private static ApiException toApiException(FeignException ex, String horizon) {
        if (ex.status() == 400) {
            return new ApiException(ErrorCode.PARAM_INVALID, "数据不足：预测模型拒绝该样本");
        }
        return new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                "ai-service 预测调用失败：HTTP " + ex.status() + "，horizon=" + horizon);
    }

    /** 中文趋势方向转 DB 枚举（CK-21）；非法值显式失败，不默认降级。 */
    private static String trendDirection(String trend) {
        if (trend == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "预测结果缺少趋势方向");
        }
        return switch (trend.trim()) {
            case "升", "UP" -> "UP";
            case "降", "DOWN" -> "DOWN";
            case "平", "FLAT" -> "FLAT";
            default -> throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "预测趋势方向非法：" + trend);
        };
    }

    /** 目标周期：下一季度取末月+1 所在季度，下一年取末月+12 所在年份（如 2027Q1 / 2027）。 */
    private static String targetPeriod(String lastMonth, String horizon) {
        YearMonth last;
        try {
            last = YearMonth.parse(lastMonth);
        } catch (RuntimeException ex) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "历史月度序列月份格式非法：" + lastMonth);
        }
        if ("QUARTER".equals(horizon)) {
            YearMonth target = last.plusMonths(1);
            return target.getYear() + "Q" + ((target.getMonthValue() - 1) / 3 + 1);
        }
        return String.valueOf(last.plusMonths(12).getYear());
    }

    private static String requireHorizon(String horizon) {
        String normalized = horizon == null ? "" : horizon.trim().toUpperCase(Locale.ROOT);
        if (!"QUARTER".equals(normalized) && !"YEAR".equals(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "预测周期非法：仅支持 QUARTER/YEAR，实际=" + horizon);
        }
        return normalized;
    }

    private static void putIfPresent(Map<String, String> filters, String key, String value) {
        if (value != null) {
            filters.put(key, value);
        }
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
