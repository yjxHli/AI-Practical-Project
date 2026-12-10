package com.xjy.data.controller;

import com.xjy.context.UserContext;
import com.xjy.data.model.AnnualConclusionGenerateCommand;
import com.xjy.data.model.AnnualStatsVO;
import com.xjy.data.model.KeyConclusion;
import com.xjy.data.service.AnnualConclusionService;
import com.xjy.data.service.AnnualStatsService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 年度统计卡与关键结论：查询年度统计，生成/重新生成年度关键结论。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/api/v1/reports/annual-stats`、
 * `/api/v1/reports/annual-conclusions/generate`。
 */
@RestController
@RequestMapping("/api/v1/reports")
public class AnnualStatsController {

    private final AnnualStatsService annualStatsService;
    private final AnnualConclusionService annualConclusionService;

    public AnnualStatsController(AnnualStatsService annualStatsService,
                                 AnnualConclusionService annualConclusionService) {
        this.annualStatsService = annualStatsService;
        this.annualConclusionService = annualConclusionService;
    }

    /** 年度统计卡；year 缺省当前年。 */
    @GetMapping("/annual-stats")
    public Result<AnnualStatsVO> annualStats(@RequestParam(required = false) Integer year) {
        return Result.success(annualStatsService.annualStats(year));
    }

    /** 生成/重新生成年度关键结论（仅「报告编制」权限）。 */
    @PostMapping("/annual-conclusions/generate")
    public Result<List<KeyConclusion>> generateConclusions(
            @RequestBody(required = false) AnnualConclusionGenerateCommand command) {
        Integer year = command == null ? null : command.year();
        return Result.success(annualConclusionService.generate(year, UserContext.current()));
    }
}
