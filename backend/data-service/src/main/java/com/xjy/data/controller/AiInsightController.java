package com.xjy.data.controller;

import com.xjy.data.model.AiInsightVO;
import com.xjy.data.service.AiInsightService;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 看板/岗位与技能分析 AI 洞察：按当前筛选周期返回摘要、新兴技能预警、置信度与热度变化。
 * Implements: spec.md#REQ-32、REQ-42；plan.md#3.2 `/api/v1/analysis/ai-insight`。
 */@RestController
public class AiInsightController {

    private final AiInsightService aiInsightService;

    public AiInsightController(AiInsightService aiInsightService) {
        this.aiInsightService = aiInsightService;
    }

    @GetMapping("/api/v1/analysis/ai-insight")
    public Result<AiInsightVO> analysisInsight(@RequestParam(required = false) String periodType,
                                               @RequestParam(required = false) String periodValue,
                                               @RequestParam(required = false) String region,
                                               @RequestParam(required = false) String industry,
                                               @RequestParam(required = false) String jobFamily) {
        return Result.success(aiInsightService.insight(filter(periodType, periodValue, region,
                industry, jobFamily)));
    }

    private static DashboardFilter filter(String periodType, String periodValue, String region,
                                          String industry, String jobFamily) {
        return new DashboardFilter(DashboardFilter.parsePeriodType(periodType), periodValue,
                region, industry, jobFamily);
    }
}
