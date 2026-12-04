package com.xjy.ai.service;

import com.xjy.ai.model.PredictYearsRequest;
import com.xjy.ai.model.PredictYearsVO;
import com.xjy.ai.prediction.PredictionModelService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 趋势预测年份推断：以历史月度有效职位序列外推 12 个月合计（复用统计时序移动平均）。
 * 序列缺失/空值显式 400“数据不足”，不返回伪造年份值（UH-13）。
 * Implements: spec.md#REQ-29、AC-35；plan.md#3.2 `/internal/ai/predict-years`、#1.2 UH-13。
 */
@Service
public class PredictYearsService {

    static final int FORECAST_MONTHS = 12;
    static final int MA_WINDOW = 3;

    private final PredictionModelService predictionModelService;

    public PredictYearsService(PredictionModelService predictionModelService) {
        this.predictionModelService = predictionModelService;
    }

    public PredictYearsVO predict(PredictYearsRequest request) {
        List<Double> series = request == null ? null : request.series();
        if (series == null || series.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                "数据不足：需要历史月度有效职位序列");
        }
        if (series.stream().anyMatch(value -> value == null)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "数据不足：历史序列存在空值");
        }

        List<Double> forecast =
            predictionModelService.movingAverage(series, MA_WINDOW, FORECAST_MONTHS);
        double annual = forecast.stream().mapToDouble(Double::doubleValue).sum();
        return new PredictYearsVO(
            Math.round(annual * 100.0) / 100.0, true, "基于最近3个月移动平均外推12个月合计");
    }
}
