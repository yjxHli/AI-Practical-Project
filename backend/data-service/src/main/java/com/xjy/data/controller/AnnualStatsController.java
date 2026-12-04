package com.xjy.data.controller;

import com.xjy.data.model.AnnualStatsVO;
import com.xjy.data.service.AnnualStatsService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 年度统计卡与关键结论。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/api/v1/reports/annual-stats`。
 */
@RestController
@RequestMapping("/api/v1/reports")
public class AnnualStatsController {

    private final AnnualStatsService annualStatsService;

    public AnnualStatsController(AnnualStatsService annualStatsService) {
        this.annualStatsService = annualStatsService;
    }

    /** 年度统计卡；year 缺省当前年。 */
    @GetMapping("/annual-stats")
    public Result<AnnualStatsVO> annualStats(@RequestParam(required = false) Integer year) {
        return Result.success(annualStatsService.annualStats(year));
    }
}
