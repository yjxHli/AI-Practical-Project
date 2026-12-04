package com.xjy.data.controller;

import com.xjy.data.model.RegionCompareVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.RegionCompareService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 区域岗位需求对比接口：统一接收 DashboardFilter 筛选（REQ-12）+ 当前账号城市 city。
 * Implements: spec.md#REQ-33、AC-97；plan.md#3.2 `/api/v1/dashboard/region-comparison`。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class RegionCompareController {

    private final RegionCompareService regionCompareService;

    public RegionCompareController(RegionCompareService regionCompareService) {
        this.regionCompareService = regionCompareService;
    }

    /** TOP6 城市横向条形：【本地】仅在账号城市上榜时标记；极差倍数与需求核心城市动态生成。 */
    @GetMapping("/region-comparison")
    public Result<RegionCompareVO> comparison(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily,
        @RequestParam(required = false) String city) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(regionCompareService.compare(filter, city));
    }
}
