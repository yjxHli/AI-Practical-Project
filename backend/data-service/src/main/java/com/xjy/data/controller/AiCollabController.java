package com.xjy.data.controller;

import com.xjy.data.model.AiCollabVO;
import com.xjy.data.stats.AiCollabService;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 协同岗位结构卡接口：统一接收 DashboardFilter 筛选（REQ-12）。
 * Implements: spec.md#REQ-30、AC-72；plan.md#3.2 `/api/v1/dashboard/ai-collab`。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class AiCollabController {

    private final AiCollabService aiCollabService;

    public AiCollabController(AiCollabService aiCollabService) {
        this.aiCollabService = aiCollabService;
    }

    /** 环形图中心=总占比；固定 2 子类图例；同比提升=PP（无进度条与协同岗位绝对数）。 */
    @GetMapping("/ai-collab")
    public Result<AiCollabVO> aiCollab(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(aiCollabService.aiCollab(filter));
    }
}
