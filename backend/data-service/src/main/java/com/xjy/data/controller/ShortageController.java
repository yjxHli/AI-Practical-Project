package com.xjy.data.controller;

import com.xjy.data.model.ShortageVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.ShortageService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 紧缺双向指标接口：统一接收 DashboardFilter 筛选（REQ-12）。
 * 课程侧快照不可用时返回 503 + traceId（UH-17），不返回 0 蒙混统计。
 * Implements: spec.md#REQ-15、AC-19；plan.md#3.2 `/api/v1/dashboard/shortage`。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class ShortageController {

    private final ShortageService shortageService;

    public ShortageController(ShortageService shortageService) {
        this.shortageService = shortageService;
    }

    /** 紧缺双向："课程有、岗位无"与"岗位要、课程无"两个数量。 */
    @GetMapping("/shortage")
    public Result<ShortageVO> shortage(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(shortageService.shortage(filter));
    }
}
