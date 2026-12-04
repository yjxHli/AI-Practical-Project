package com.xjy.data.controller;

import com.xjy.data.model.EnterpriseCoverageVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.EnterpriseCoverageService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据覆盖企业卡接口：统一接收 DashboardFilter 筛选（REQ-12）。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2 `/api/v1/dashboard/enterprise-coverage`。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class EnterpriseCoverageController {

    private final EnterpriseCoverageService enterpriseCoverageService;

    public EnterpriseCoverageController(EnterpriseCoverageService enterpriseCoverageService) {
        this.enterpriseCoverageService = enterpriseCoverageService;
    }

    /** 去重企业主体数 + 本期新增 + 覆盖城市数 + 目标企业覆盖率（清单缺失显式基准缺失）。 */
    @GetMapping("/enterprise-coverage")
    public Result<EnterpriseCoverageVO> coverage(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(enterpriseCoverageService.coverage(filter));
    }
}
