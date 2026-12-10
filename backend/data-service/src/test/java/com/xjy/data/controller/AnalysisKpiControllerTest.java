package com.xjy.data.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.data.model.AiCollabVO;
import com.xjy.data.model.AnalysisKpiVO;
import com.xjy.data.model.EnterpriseCoverageVO;
import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.stats.AnalysisKpiService;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.JobStructureService;
import com.xjy.data.stats.SkillJobMatrixService;
import com.xjy.data.stats.SkillTrendService;
import com.xjy.data.stats.StatsCalculator;
import com.xjy.web.GlobalExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * T221 分析页框架 API 测试：4 张 KPI 卡与筛选联动（AC-41）。
 * 四卡口径与看板一致（去重、时间归属），缺失数据显式标注、不伪造。
 * Implements: spec.md#REQ-39、AC-41；plan.md#3.2 `/api/v1/analysis/kpi`（v3.8）。
 */
@DisplayName("分析页框架 API（REQ-39/AC-41）")
class AnalysisKpiControllerTest {

  private AnalysisKpiService analysisKpiService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    analysisKpiService = mock(AnalysisKpiService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(
            new AnalysisController(analysisKpiService, mock(JobStructureService.class),
                mock(SkillTrendService.class), mock(SkillJobMatrixService.class)))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-41 应用筛选：4 张 KPI 卡按条件联动，微型折线与有效样本数口径齐备")
  void ac41_returnsFourKpisWithFilterAndSampleNote() throws Exception {
    when(analysisKpiService.kpi(any())).thenReturn(new AnalysisKpiVO(
        new JobDemandCardVO(
            1200L,
            StatsCalculator.ChangeRate.computable(20.0),
            StatsCalculator.ChangeRate.computable(25.0),
            List.of(
                new JobDemandCardVO.TrendPoint("07-01", 40),
                new JobDemandCardVO.TrendPoint("07-02", 42)),
            "去重职位数"),
        new AnalysisKpiVO.SkillHeatKpi(68.5, 12L, 3L, 45L),
        new AiCollabVO(
            30.0,
            List.of(
                new AiCollabVO.SubtypeRatio("AI_APP_DEV", "AI 应用开发", 20.0),
                new AiCollabVO.SubtypeRatio("AI_TEST_OPS", "AI 辅助测试·运维", 10.0)),
            new AiCollabVO.PpChange(true, 5.0),
            "去重有效职位数", false),
        new EnterpriseCoverageVO(320L, 15L, 40L, 500L, 250L, 50.0, "去重企业主体数"),
        new AnalysisKpiVO.JobCategoryKpi(86L, 7L, false),
        new AnalysisKpiVO.RecruitCycleKpi(18.5),
        new AnalysisKpiVO.CourseCoverageKpi(42.5, 51L, 120L, null, false),
        new AnalysisKpiVO.SupplyDemandKpi(true, 2.4, 1200L, 500L, "岗位需求 : 人才供给（演示数据）"),
        1200L,
        "有效样本=去重后岗位数，时间归属=招聘需求发布时间"));

    mockMvc.perform(get("/api/v1/analysis/kpi")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q3")
            .param("region", "江苏省")
            .param("industry", "互联网")
            .param("jobFamily", "SOFTWARE_RD"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.jobDemand.totalJobs").value(1200))
        .andExpect(jsonPath("$.data.jobDemand.yoy.percent").value(20.0))
        .andExpect(jsonPath("$.data.jobDemand.periodOverPeriod.percent").value(25.0))
        .andExpect(jsonPath("$.data.jobDemand.trend.length()").value(2))
        .andExpect(jsonPath("$.data.jobDemand.trend[0].label").value("07-01"))
        .andExpect(jsonPath("$.data.skillHeat.avgHeatIndex").value(68.5))
        .andExpect(jsonPath("$.data.skillHeat.risingTagCount").value(12))
        .andExpect(jsonPath("$.data.skillHeat.fallingTagCount").value(3))
        .andExpect(jsonPath("$.data.skillHeat.distinctTagCount").value(45))
        .andExpect(jsonPath("$.data.aiCollab.totalRatioPercent").value(30.0))
        .andExpect(jsonPath("$.data.aiCollab.subtypes.length()").value(2))
        .andExpect(jsonPath("$.data.aiCollab.yoyPp.pp").value(5.0))
        .andExpect(jsonPath("$.data.enterpriseCoverage.companyCount").value(320))
        .andExpect(jsonPath("$.data.enterpriseCoverage.targetCoveragePercent").value(50.0))
        .andExpect(jsonPath("$.data.jobCategory.totalCategoryCount").value(86))
        .andExpect(jsonPath("$.data.jobCategory.newCategoryCount").value(7))
        .andExpect(jsonPath("$.data.recruitCycle.averageDays").value(18.5))
        .andExpect(jsonPath("$.data.courseCoverage.coveragePercent").value(42.5))
        .andExpect(jsonPath("$.data.courseCoverage.coveredJobCount").value(51))
        .andExpect(jsonPath("$.data.courseCoverage.labeledJobCount").value(120))
        .andExpect(jsonPath("$.data.effectiveSampleCount").value(1200))
        .andExpect(jsonPath("$.data.sampleNote", containsString("招聘需求发布时间")));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(analysisKpiService).kpi(captor.capture());
    DashboardFilter filter = captor.getValue();
    assertThat(filter.periodType()).isEqualTo(PeriodType.QUARTER);
    assertThat(filter.periodValue()).isEqualTo("2026Q3");
    assertThat(filter.region()).isEqualTo("江苏省");
    assertThat(filter.industry()).isEqualTo("互联网");
    assertThat(filter.jobFamily()).isEqualTo("SOFTWARE_RD");
  }

  @Test
  @DisplayName("AC-41 缺失数据：技能热度均值显式为空，升降标签数为 0，不伪造数值")
  void ac41_missingHeatDataIsExplicitNull() throws Exception {
    when(analysisKpiService.kpi(any())).thenReturn(new AnalysisKpiVO(
        new JobDemandCardVO(
            0L,
            StatsCalculator.ChangeRate.notComputable(),
            StatsCalculator.ChangeRate.notComputable(),
            List.of(),
            "去重职位数"),
        new AnalysisKpiVO.SkillHeatKpi(null, 0L, 0L, 0L),
        new AiCollabVO(
            null,
            List.of(
                new AiCollabVO.SubtypeRatio("AI_APP_DEV", "AI 应用开发", null),
                new AiCollabVO.SubtypeRatio("AI_TEST_OPS", "AI 辅助测试·运维", null)),
            new AiCollabVO.PpChange(false, null),
            "去重有效职位数", false),
        new EnterpriseCoverageVO(0L, 0L, 0L, 0L, 0L, null, "去重企业主体数"),
        new AnalysisKpiVO.JobCategoryKpi(0L, 0L, false),
        new AnalysisKpiVO.RecruitCycleKpi(null),
        new AnalysisKpiVO.CourseCoverageKpi(null, 0L, 0L, "无已打标岗位", false),
        new AnalysisKpiVO.SupplyDemandKpi(false, null, 0L, 0L, "暂无人才供给演示数据"),
        0L,
        "有效样本=去重后岗位数，时间归属=招聘需求发布时间"));

    mockMvc.perform(get("/api/v1/analysis/kpi")
            .param("periodType", "YEAR")
            .param("periodValue", "2026"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.jobDemand.yoy.computable").value(false))
        .andExpect(jsonPath("$.data.jobDemand.yoy.percent").value(nullValue()))
        .andExpect(jsonPath("$.data.skillHeat.avgHeatIndex").value(nullValue()))
        .andExpect(jsonPath("$.data.skillHeat.risingTagCount").value(0))
        .andExpect(jsonPath("$.data.skillHeat.fallingTagCount").value(0))
        .andExpect(jsonPath("$.data.aiCollab.yoyPp.computable").value(false))
        .andExpect(jsonPath("$.data.enterpriseCoverage.targetCoveragePercent").value(nullValue()))
        .andExpect(jsonPath("$.data.recruitCycle.averageDays").value(nullValue()))
        .andExpect(jsonPath("$.data.courseCoverage.coveragePercent").value(nullValue()))
        .andExpect(jsonPath("$.data.courseCoverage.note").value("无已打标岗位"))
        .andExpect(jsonPath("$.data.effectiveSampleCount").value(0));
  }

  @Test
  @DisplayName("REQ-12 非法周期参数：显式 400（PARAM_INVALID）")
  void invalidPeriodIsRejected() throws Exception {
    mockMvc.perform(get("/api/v1/analysis/kpi")
            .param("periodType", "YEAR")
            .param("periodValue", "2026Q3"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("分析周期")));
  }
}
