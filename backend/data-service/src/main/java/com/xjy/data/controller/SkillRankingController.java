package com.xjy.data.controller;

import com.xjy.data.model.SkillRankingVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.SkillRankingService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 技能热度排行接口：统一接收 DashboardFilter 筛选（REQ-12）+ Top N 参数。
 * Implements: spec.md#REQ-32、AC-96；plan.md#3.2 `/api/v1/dashboard/skill-ranking`。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class SkillRankingController {

    private final SkillRankingService skillRankingService;

    public SkillRankingController(SkillRankingService skillRankingService) {
        this.skillRankingService = skillRankingService;
    }

    /** Top N 综合得分排行（满分 100），含增长率与"新晋"标签（首次出现且入榜）。 */
    @GetMapping("/skill-ranking")
    public Result<SkillRankingVO> ranking(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily,
        @RequestParam(required = false) Integer topN) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(skillRankingService.ranking(filter, topN));
    }
}
