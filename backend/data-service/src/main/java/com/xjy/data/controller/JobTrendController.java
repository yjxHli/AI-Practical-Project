package com.xjy.data.controller;

import com.xjy.data.model.JobTrendVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.JobTrendService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 岗位需求趋势接口：统一接收 DashboardFilter 筛选（REQ-12）+ 视图粒度 view=month|year。
 * Implements: spec.md#REQ-29、AC-35；plan.md#3.2 `/api/v1/dashboard/job-trend`。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class JobTrendController {

    private final JobTrendService jobTrendService;

    public JobTrendController(JobTrendService jobTrendService) {
        this.jobTrendService = jobTrendService;
    }

    /** 3 岗位族多折线 + 底部各族当期总量/同比；预测年份与不可用年份显式标注。 */
    @GetMapping("/job-trend")
    public Result<JobTrendVO> jobTrend(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily,
        @RequestParam(required = false) String view) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(jobTrendService.jobTrend(filter, view));
    }
}
