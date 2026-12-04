package com.xjy.data.controller;

import com.xjy.data.model.JobDetailVO;
import com.xjy.data.model.PageVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.JobDetailService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 岗位需求明细接口：统一接收 DashboardFilter 筛选（REQ-12）+ 分页参数。
 * Implements: spec.md#REQ-35、AC-37；plan.md#3.2 `/api/v1/dashboard/job-details`。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class JobDetailController {

    private final JobDetailService jobDetailService;

    public JobDetailController(JobDetailService jobDetailService) {
        this.jobDetailService = jobDetailService;
    }

    /** 全部聚合岗位按需求量降序分页；同比无法计算显式标注；无紧缺指数与状态字段。 */
    @GetMapping("/job-details")
    public Result<PageVO<JobDetailVO>> jobDetails(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(jobDetailService.jobDetails(filter, page, size));
    }
}
