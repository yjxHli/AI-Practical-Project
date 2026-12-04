package com.xjy.ai.service;

import com.xjy.ai.client.ModelCallException;
import com.xjy.ai.client.ModelHttpClient;
import com.xjy.ai.mapper.AiCallLogMapper;
import com.xjy.ai.model.AiCallLog;
import com.xjy.ai.model.AiTaskKind;
import com.xjy.ai.model.AppliedModelConfig;
import com.xjy.ai.model.PredictionRequest;
import com.xjy.ai.model.PredictionVO;
import com.xjy.ai.mq.TaggingModelClient;
import com.xjy.ai.prediction.PredictionModelService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * 人才需求预测：历史月度有效职位序列 + 筛选条件交给外部大模型产出预测值/趋势/增长提示，
 * 统计时序模型仅用于回测 MAPE（≤20% 达标）。模型不可用或输出非法时显式失败，不伪造。
 * Implements: spec.md#REQ-72、AC-98；plan.md#1.4 AD-18（2026-12-02 用户裁决：外部大模型预测）。
 */
@Service
public class PredictionAiService {

    private static final Logger log = LoggerFactory.getLogger(PredictionAiService.class);
    private static final String TASK_TYPE = "DEMAND_PREDICTION";
    private static final int ERROR_MESSAGE_MAX_LENGTH = 1000;

    private final ModelRouteService modelRouteService;
    private final ModelHttpClient modelHttpClient;
    private final QuotaGuard quotaGuard;
    private final PredictionModelService predictionModelService;
    private final ModelRuntimeRegistry modelRuntimeRegistry;
    private final AiCallLogMapper aiCallLogMapper;
    private final Clock clock;

    public PredictionAiService(ModelRouteService modelRouteService,
                               ModelHttpClient modelHttpClient, QuotaGuard quotaGuard,
                               PredictionModelService predictionModelService,
                               ModelRuntimeRegistry modelRuntimeRegistry,
                               AiCallLogMapper aiCallLogMapper, Clock clock) {
        this.modelRouteService = modelRouteService;
        this.modelHttpClient = modelHttpClient;
        this.quotaGuard = quotaGuard;
        this.predictionModelService = predictionModelService;
        this.modelRuntimeRegistry = modelRuntimeRegistry;
        this.aiCallLogMapper = aiCallLogMapper;
        this.clock = clock;
    }

    public PredictionVO predict(PredictionRequest request) {
        List<Double> series = PredictionModelService.requireSeries(request);
        String horizon = PredictionModelService.requireHorizon(request.horizon());

        Long selected = modelRouteService.selectModel();
        if (selected == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "未配置可用的 AI 模型，无法执行人才需求预测");
        }
        long modelId = selected;
        quotaGuard.checkAllowed(AiTaskKind.CORE, modelId);

        long startedAt = clock.millis();
        try {
            TaggingModelClient.CallResult<ModelHttpClient.DemandPrediction> result =
                    modelHttpClient.predictDemand(modelId, series, horizon, request.filters());
            long duration = clock.millis() - startedAt;
            modelRouteService.recordResult(modelId, true, duration);
            if (result.tokenUsage() > 0) {
                quotaGuard.recordUsage(modelId, result.tokenUsage());
            }
            saveDiagnostic(modelId, digest(series, horizon), duration, "SUCCESS", null, null);

            ModelHttpClient.DemandPrediction prediction = result.value();
            double mape = predictionModelService.backtestMape(series);
            boolean qualified = mape <= PredictionModelService.MAPE_THRESHOLD;
            String growthHint = prediction.growthHint() != null ? prediction.growthHint()
                    : defaultGrowthHint(series, prediction.predictedValue(), horizon);
            return new PredictionVO(horizon, prediction.predictedValue(),
                    prediction.trendDirection(), growthHint, round(mape),
                    qualified, mapeNote(mape, qualified), modelVersion(modelId),
                    LocalDateTime.now(clock));
        } catch (RuntimeException ex) {
            long duration = clock.millis() - startedAt;
            modelRouteService.recordResult(modelId, false, duration);
            saveDiagnostic(modelId, digest(series, horizon), duration, "FAILURE",
                    errorCodeOf(ex), ex.getMessage());
            log.warn("人才需求预测调用失败 horizon={}, modelId={}", horizon, modelId, ex);
            throw ex;
        }
    }

    private static String digest(List<Double> series, String horizon) {
        return "horizon=" + horizon + ", sampleMonths=" + series.size()
                + ", latest=" + series.get(series.size() - 1);
    }

    private static String defaultGrowthHint(List<Double> series, double predicted,
                                            String horizon) {
        double latest = series.get(series.size() - 1);
        if (latest == 0) {
            return "预计" + ("QUARTER".equals(horizon) ? "下一季度" : "下一年")
                    + "月均岗位需求与最新月基本持平";
        }
        double growth = (predicted - latest) / latest * 100;
        String direction = growth > 0.5 ? "增长" : (growth < -0.5 ? "下降" : "基本持平");
        return String.format(Locale.ROOT, "预计%s月均岗位需求较最新月%s %.1f%%",
                "QUARTER".equals(horizon) ? "下一季度" : "下一年", direction, Math.abs(growth));
    }

    private static String mapeNote(double mape, boolean qualified) {
        return qualified
                ? String.format(Locale.ROOT, "统计回测 MAPE %.1f%% 达标（≤20%%）", mape)
                : String.format(Locale.ROOT, "统计回测 MAPE %.1f%% 未达标（>20%%）", mape);
    }

    private String modelVersion(long modelId) {
        AppliedModelConfig config = modelRuntimeRegistry.find(modelId);
        String name = config == null || config.modelName() == null || config.modelName().isBlank()
                ? String.valueOf(modelId) : config.modelName();
        return "llm-" + name;
    }

    private void saveDiagnostic(long modelId, String digest, long duration, String status,
                                String errorCode, String errorMessage) {
        AiCallLog callLog = new AiCallLog();
        callLog.setTaskType(TASK_TYPE);
        callLog.setBizRef("PREDICTION-" + digest);
        callLog.setModelId(modelId);
        callLog.setRequestDigest(truncate(digest));
        callLog.setDurationMs(Math.toIntExact(duration));
        callLog.setCallStatus(status);
        callLog.setErrorCode(errorCode);
        callLog.setErrorMessage(truncate(errorMessage));
        try {
            aiCallLogMapper.insert(callLog);
        } catch (RuntimeException ex) {
            log.error("人才需求预测诊断记录写入失败 digest={}", digest, ex);
        }
    }

    private static String errorCodeOf(RuntimeException ex) {
        if (ex instanceof ModelCallException modelCallException) {
            return modelCallException.getErrorCode();
        }
        return ex instanceof ApiException apiException
                ? apiException.getErrorCode().getCode() : "AI_CALL_FAILED";
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= ERROR_MESSAGE_MAX_LENGTH
                ? value : value.substring(0, ERROR_MESSAGE_MAX_LENGTH);
    }
}
