package com.xjy.data.controller;

import com.xjy.data.model.PredictionVO;
import com.xjy.data.prediction.PredictionService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 岗位需求预测查询接口：区域/行业/岗位族筛选 + 下一季度/下一年；数据不足 400、模型不可用 503。
 * Implements: plan.md#3.2 /api/v1/analysis/prediction；spec.md#REQ-72、AC-98。
 */
@RestController
@RequestMapping("/api/v1/analysis")
public class PredictionController {

    private final PredictionService predictionService;

    public PredictionController(PredictionService predictionService) {
        this.predictionService = predictionService;
    }

    @GetMapping("/prediction")
    public Result<PredictionVO> predict(@RequestParam(defaultValue = "QUARTER") String horizon,
                                        @RequestParam(required = false) String region,
                                        @RequestParam(required = false) String industry,
                                        @RequestParam(required = false) String jobFamily) {
        return Result.success(predictionService.predict(horizon, region, industry, jobFamily));
    }
}
