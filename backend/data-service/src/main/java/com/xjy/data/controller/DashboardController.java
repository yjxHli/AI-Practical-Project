package com.xjy.data.controller;

import com.xjy.data.model.EmergingWarningVO;
import com.xjy.data.model.FilterOptionsVO;
import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.model.LatestPeriodVO;
import com.xjy.data.service.DashboardService;
import com.xjy.data.service.FilterOptionService;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.EmergingWarningService;
import java.util.List;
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
    private final EmergingWarningService emergingWarningService;
    private final FilterOptionService filterOptionService;

    public DashboardController(DashboardService dashboardService,
                               EmergingWarningService emergingWarningService,
                               FilterOptionService filterOptionService) {
        this.dashboardService = dashboardService;
        this.emergingWarningService = emergingWarningService;
        this.filterOptionService = filterOptionService;
    }

    /** 筛选枚举：区域（工作城市）、行业与岗位族由后端字典提供，看板与分析页共用。 */
    @GetMapping("/filter-options")
    public Result<FilterOptionsVO> filterOptions() {
        return Result.success(filterOptionService.options());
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

    /** 新兴技能预警：高增长且未被课程覆盖的技能（最多 4 条）。 */
    @GetMapping("/emerging-warnings")
    public Result<List<EmergingWarningVO>> emergingWarnings(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(emergingWarningService.warnings(filter));
    }
}
