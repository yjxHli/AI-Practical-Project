package com.xjy.data.controller;

import com.xjy.data.model.SkillHeatCardVO;
import com.xjy.data.service.SkillHeatCardService;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 技能标签热度卡接口：统一接收 DashboardFilter 筛选（REQ-12）。
 * Implements: spec.md#REQ-12、REQ-14、AC-14、AC-18；plan.md#3.2 `/api/v1/dashboard/skill-heat`。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class SkillHeatCardController {

    private final SkillHeatCardService skillHeatCardService;

    public SkillHeatCardController(SkillHeatCardService skillHeatCardService) {
        this.skillHeatCardService = skillHeatCardService;
    }

    /** 技能标签热度卡：去重标签数 + 上期新增数 + 紧缺项数 + 按月去重标签数量柱图。 */
    @GetMapping("/skill-heat")
    public Result<SkillHeatCardVO> skillHeat(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(skillHeatCardService.skillHeat(filter));
    }
}
