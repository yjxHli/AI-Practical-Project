package com.xjy.data.controller;

import com.xjy.data.model.AnalysisKpiVO;
import com.xjy.data.model.JobStructureVO;
import com.xjy.data.model.MatrixVO;
import com.xjy.data.model.SkillTrendVO;
import com.xjy.data.stats.AnalysisKpiService;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.JobStructureService;
import com.xjy.data.stats.SkillJobMatrixService;
import com.xjy.data.stats.SkillTrendService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 分析页接口：4 张 KPI 卡、岗位需求结构、技能热度趋势与技能-岗位关联，统一接收 DashboardFilter 筛选。
 * Implements: spec.md#REQ-39、REQ-41、REQ-42、REQ-43、AC-41~AC-44；plan.md#3.2 `/api/v1/analysis/*`。
 */
@RestController
@RequestMapping("/api/v1/analysis")
public class AnalysisController {

    private final AnalysisKpiService analysisKpiService;
    private final JobStructureService jobStructureService;
    private final SkillTrendService skillTrendService;
    private final SkillJobMatrixService skillJobMatrixService;

    public AnalysisController(AnalysisKpiService analysisKpiService,
                              JobStructureService jobStructureService,
                              SkillTrendService skillTrendService,
                              SkillJobMatrixService skillJobMatrixService) {
        this.analysisKpiService = analysisKpiService;
        this.jobStructureService = jobStructureService;
        this.skillTrendService = skillTrendService;
        this.skillJobMatrixService = skillJobMatrixService;
    }

    /** 4 张 KPI（岗位需求总量/技能标签热度/AI 协同岗位结构/数据覆盖企业）+ 有效样本数口径。 */
    @GetMapping("/kpi")
    public Result<AnalysisKpiVO> kpi(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(analysisKpiService.kpi(filter));
    }

    /** 岗位需求结构：组合图 + 城市 TOP6 + 明细（含紧缺指数），支持阈值筛选与岗位/技能下钻。 */
    @GetMapping("/job-structure")
    public Result<JobStructureVO> jobStructure(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily,
        @RequestParam(required = false) Double scarcityThreshold,
        @RequestParam(required = false) String jobName,
        @RequestParam(required = false) Long skillTagId) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(jobStructureService.jobStructure(
            filter, scarcityThreshold, jobName, skillTagId));
    }

    /** 技能热度趋势：核心技能季度热度折线、升降统计与明细（含课程覆盖率/更新提示）。 */
    @GetMapping("/skill-trend")
    public Result<SkillTrendVO> skillTrend(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(skillTrendService.skillTrend(filter));
    }

    /** 技能-岗位关联：0-1 关联矩阵、关联洞察与高关联能力组合清单。 */
    @GetMapping("/skill-job-matrix")
    public Result<MatrixVO> skillJobMatrix(
        @RequestParam(required = false) String periodType,
        @RequestParam(required = false) String periodValue,
        @RequestParam(required = false) String region,
        @RequestParam(required = false) String industry,
        @RequestParam(required = false) String jobFamily) {
        DashboardFilter filter = new DashboardFilter(
            DashboardFilter.parsePeriodType(periodType), periodValue, region, industry, jobFamily);
        return Result.success(skillJobMatrixService.matrix(filter));
    }
}
