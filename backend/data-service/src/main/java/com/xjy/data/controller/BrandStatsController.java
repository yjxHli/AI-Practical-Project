package com.xjy.data.controller;

import com.xjy.data.model.BrandStatsVO;
import com.xjy.data.service.BrandStatsService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录页品牌统计接口（登录页无需鉴权，去重口径实时计算）。
 * Implements: plan.md#3.2 /api/v1/brand/stats；spec.md#REQ-28、AC-33。
 */
@RestController
@RequestMapping("/api/v1/brand")
public class BrandStatsController {

    private final BrandStatsService brandStatsService;

    public BrandStatsController(BrandStatsService brandStatsService) {
        this.brandStatsService = brandStatsService;
    }

    @GetMapping("/stats")
    public Result<BrandStatsVO> stats() {
        return Result.success(brandStatsService.stats());
    }
}
