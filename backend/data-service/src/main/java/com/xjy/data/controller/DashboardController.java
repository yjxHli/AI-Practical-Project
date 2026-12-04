package com.xjy.data.controller;

import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.model.LatestPeriodVO;
import com.xjy.data.service.DashboardService;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 产业数据看板接口：统一接收 DashboardFilter 筛选（REQ-12）。
 * Implements: spec.md#REQ-12、REQ-13、AC-14、AC-15、AC-16、AC-17；plan.md#3.2。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    /** 岗位需求总量卡：去重岗位数 + 同比/环比 + 微趋势（无法计算显式标注）。 */
    @GetMapping("/job-demand")
    public Result<JobDemandCardVO> jobDemand(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(dashboardService.jobDemand(filter));
    }

    /** 最新有数据周期：前端首次进入自动回退默认周期（无数据返回 null）。 */
    @GetMapping("/latest-period")
    public Result<LatestPeriodVO> latestPeriod() {
        return Result.success(dashboardService.latestPeriod());
    }
}
