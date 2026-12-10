package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.JobDetailMapper;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.mapper.TalentSupplyMapper;
import com.xjy.data.model.AiCollabVO;
import com.xjy.data.model.AnalysisKpiVO;
import com.xjy.data.model.EnterpriseCoverageVO;
import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.TagFrequencyCount;
import com.xjy.data.service.DashboardService;
import com.xjy.data.service.SkillHeatCalculator;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T221 分析页 4 KPI 聚合服务测试：技能标签热度均值/升降标签数与样本数口径（AC-41）。
 * 四卡复用看板服务与 {@link SkillHeatCalculator}（ASM-10/C-09），本测试聚焦热度聚合口径。
 * Implements: spec.md#REQ-39、AC-41；plan.md#3.2 `/api/v1/analysis/kpi`。
 */
@DisplayName("分析页 KPI 聚合服务（REQ-39/AC-41）")
class AnalysisKpiServiceTest {

  private DashboardService dashboardService;
  private AiCollabService aiCollabService;
  private EnterpriseCoverageService enterpriseCoverageService;
  private SkillRankingMapper skillRankingMapper;
  private SkillHeatCalculator skillHeatCalculator;
  private JobDetailMapper jobDetailMapper;
  private StatsMapper statsMapper;
  private ShortageService shortageService;
  private TalentSupplyMapper talentSupplyMapper;
  private AnalysisKpiService analysisKpiService;

  @BeforeEach
  void setUp() {
    dashboardService = mock(DashboardService.class);
    aiCollabService = mock(AiCollabService.class);
    enterpriseCoverageService = mock(EnterpriseCoverageService.class);
    skillRankingMapper = mock(SkillRankingMapper.class);
    skillHeatCalculator = mock(SkillHeatCalculator.class);
    jobDetailMapper = mock(JobDetailMapper.class);
    statsMapper = mock(StatsMapper.class);
    shortageService = mock(ShortageService.class);
    talentSupplyMapper = mock(TalentSupplyMapper.class);
    when(talentSupplyMapper.sumSupply(any(), any())).thenReturn(0L);
    analysisKpiService = new AnalysisKpiService(
        dashboardService, aiCollabService, enterpriseCoverageService,
        skillRankingMapper, skillHeatCalculator, jobDetailMapper, statsMapper, shortageService,
        talentSupplyMapper);
  }

  @Test
  @DisplayName("AC-41 技能标签热度：热度均值取全部标签平均，升降标签数按同比正负统计")
  void ac41_skillHeatAveragesAllTagsAndCountsRisingFalling() {
    DashboardFilter filter = new DashboardFilter(
        DashboardFilter.PeriodType.QUARTER, "2026Q3", "江苏省", "互联网", "SOFTWARE_RD");
    JobDemandCardVO demand = new JobDemandCardVO(
        120L, StatsCalculator.ChangeRate.computable(20.0),
        StatsCalculator.ChangeRate.computable(10.0), List.of(), "去重职位数");
    when(dashboardService.jobDemand(filter)).thenReturn(demand);
    when(aiCollabService.aiCollab(filter)).thenReturn(new AiCollabVO(
        null, List.of(), new AiCollabVO.PpChange(false, null), "去重有效职位数", false));
    when(enterpriseCoverageService.coverage(filter)).thenReturn(new EnterpriseCoverageVO(
        10L, 1L, 2L, 0L, 0L, null, "去重企业主体数"));

    when(skillRankingMapper.listTagStats(any())).thenReturn(List.of(
        new SkillTagStat(1L, "Java", 100L, 30000.0),
        new SkillTagStat(2L, "Python", 50L, 20000.0),
        new SkillTagStat(3L, "Rust", 10L, null)));
    when(skillRankingMapper.listTagFrequency(any())).thenReturn(List.of(
        new TagFrequencyCount(1L, 50L),
        new TagFrequencyCount(2L, 80L)));
    when(skillRankingMapper.averageSalary(any())).thenReturn(25000.0);
    when(jobDetailMapper.countJobNames(any())).thenReturn(86L);
    when(jobDetailMapper.countNewJobNames(any())).thenReturn(7L);
    when(statsMapper.averageRecruitDays(any())).thenReturn(12.34);
    when(statsMapper.countJobs(any())).thenReturn(20L);
    when(shortageService.courseStandardTagIds()).thenReturn(Set.of(1L, 2L));
    when(statsMapper.countJobsWithStdTags(any(), any())).thenReturn(5L);

    when(skillHeatCalculator.compute(eq(100L), eq(50L), eq(30000.0), eq(100L), eq(25000.0)))
        .thenReturn(new SkillHeatCalculator.Heat(90.0, 100.0, false));
    when(skillHeatCalculator.compute(eq(50L), eq(80L), eq(20000.0), eq(100L), eq(25000.0)))
        .thenReturn(new SkillHeatCalculator.Heat(40.0, -37.5, false));
    when(skillHeatCalculator.compute(eq(10L), eq(0L), eq(null), eq(100L), eq(25000.0)))
        .thenReturn(new SkillHeatCalculator.Heat(20.0, 100.0, false));

    AnalysisKpiVO kpi = analysisKpiService.kpi(filter);

    assertThat(kpi.skillHeat().avgHeatIndex()).isEqualTo(50.0);
    assertThat(kpi.skillHeat().risingTagCount()).isEqualTo(2L);
    assertThat(kpi.skillHeat().fallingTagCount()).isEqualTo(1L);
    assertThat(kpi.skillHeat().distinctTagCount()).isEqualTo(3L);
    assertThat(kpi.jobCategory().totalCategoryCount()).isEqualTo(86L);
    assertThat(kpi.jobCategory().newCategoryCount()).isEqualTo(7L);
    assertThat(kpi.recruitCycle().averageDays()).isEqualTo(12.3);
    assertThat(kpi.courseCoverage().coveragePercent()).isEqualTo(25.0);
    assertThat(kpi.courseCoverage().coveredJobCount()).isEqualTo(5L);
    assertThat(kpi.courseCoverage().labeledJobCount()).isEqualTo(20L);
    assertThat(kpi.courseCoverage().note()).isNull();
    assertThat(kpi.effectiveSampleCount()).isEqualTo(120L);
    assertThat(kpi.sampleNote()).contains("招聘需求发布时间");
    assertThat(kpi.jobDemand()).isSameAs(demand);
  }

  @Test
  @DisplayName("AC-41 无标签数据：热度均值显式为空、升降数为 0，不调用计算器也不伪造 0 均值")
  void ac41_noTagsYieldsNullAverage() {
    DashboardFilter filter = new DashboardFilter(
        DashboardFilter.PeriodType.YEAR, "2026", null, null, null);
    when(dashboardService.jobDemand(filter)).thenReturn(new JobDemandCardVO(
        0L, StatsCalculator.ChangeRate.notComputable(),
        StatsCalculator.ChangeRate.notComputable(), List.of(), "去重职位数"));
    when(aiCollabService.aiCollab(filter)).thenReturn(new AiCollabVO(
        null, List.of(), new AiCollabVO.PpChange(false, null), "去重有效职位数", false));
    when(enterpriseCoverageService.coverage(filter)).thenReturn(new EnterpriseCoverageVO(
        0L, 0L, 0L, 0L, 0L, null, "去重企业主体数"));
    when(skillRankingMapper.listTagStats(any())).thenReturn(List.of());
    when(skillRankingMapper.listTagFrequency(any())).thenReturn(List.of());
    when(skillRankingMapper.averageSalary(any())).thenReturn(null);
    when(statsMapper.averageRecruitDays(any())).thenReturn(null);
    when(statsMapper.countJobs(any())).thenReturn(0L);

    AnalysisKpiVO kpi = analysisKpiService.kpi(filter);

    assertThat(kpi.recruitCycle().averageDays()).isNull();
    assertThat(kpi.courseCoverage().coveragePercent()).isNull();
    assertThat(kpi.courseCoverage().note()).isEqualTo("无已打标岗位");

    assertThat(kpi.skillHeat().avgHeatIndex()).isNull();
    assertThat(kpi.skillHeat().risingTagCount()).isZero();
    assertThat(kpi.skillHeat().fallingTagCount()).isZero();
    assertThat(kpi.skillHeat().distinctTagCount()).isZero();
    verify(skillHeatCalculator, never()).compute(
        org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(),
        any(), org.mockito.ArgumentMatchers.anyLong(), any());
  }
}
