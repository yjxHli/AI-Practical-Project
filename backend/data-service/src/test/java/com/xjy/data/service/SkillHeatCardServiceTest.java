package com.xjy.data.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.SkillHeatMapper;
import com.xjy.data.model.MonthlyTagCount;
import com.xjy.data.model.SkillHeatCardVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.ShortagePort;
import com.xjy.data.stats.StatsCriteria;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * T158 技能标签热度卡口径测试（时间归属=招聘需求发布时间；新增=首次出现落在本期）。
 * Implements: spec.md#REQ-14、AC-18、INV-06；plan.md#3.2、#5.2。
 */
@DisplayName("SkillHeatCardService 技能标签热度卡（AC-18）")
class SkillHeatCardServiceTest {

  private SkillHeatMapper skillHeatMapper;
  private ShortagePort shortagePort;
  private SkillHeatCardService skillHeatCardService;

  @BeforeEach
  void setUp() {
    skillHeatMapper = mock(SkillHeatMapper.class);
    shortagePort = mock(ShortagePort.class);
    skillHeatCardService = new SkillHeatCardService(skillHeatMapper, shortagePort,
        mock(com.xjy.data.mapper.StatsMapper.class));
  }

  @Test
  @DisplayName("AC-18 季度：显示去重标签数、较上季度新增数（首次出现判定）、紧缺项数与按月柱图")
  void quarterlyCardReturnsDistinctNewShortageAndMonthlyTrend() {
    LocalDate start = LocalDate.of(2026, 7, 1);
    LocalDate end = LocalDate.of(2026, 9, 30);
    StatsCriteria criteria = new StatsCriteria(
        Scope.LABELED_JOB, start, end, "江苏省", "互联网", "SOFTWARE_RD");
    DashboardFilter filter =
        new DashboardFilter(PeriodType.QUARTER, "2026Q3", "江苏省", "互联网", "SOFTWARE_RD");
    when(skillHeatMapper.countDistinctTags(criteria)).thenReturn(42L);
    when(skillHeatMapper.countNewTags(criteria)).thenReturn(7L);
    when(shortagePort.countShortage(filter)).thenReturn(5L);
    when(skillHeatMapper.countDistinctTagsByMonth(criteria))
        .thenReturn(List.of(MonthlyTagCount.of(7, 10), MonthlyTagCount.of(9, 22)));

    SkillHeatCardVO card = skillHeatCardService.skillHeat(filter);

    assertThat(card.distinctTagCount()).isEqualTo(42);
    assertThat(card.newTagCount()).isEqualTo(7);
    assertThat(card.shortageCount()).isEqualTo(5);
    assertThat(card.monthlyTrend()).hasSize(3);
    assertThat(card.monthlyTrend().get(0).label()).isEqualTo("2026-07");
    assertThat(card.monthlyTrend().get(0).count()).isEqualTo(10);
    assertThat(card.monthlyTrend().get(1).label()).isEqualTo("2026-08");
    assertThat(card.monthlyTrend().get(1).count()).isZero();
    assertThat(card.monthlyTrend().get(2).label()).isEqualTo("2026-09");
    assertThat(card.monthlyTrend().get(2).count()).isEqualTo(22);
  }

  @Test
  @DisplayName("AC-18 年度：柱状图按月返回 12 个点，缺失月份补 0")
  void yearlyCardReturnsTwelveMonthlyPointsWithZeroFill() {
    LocalDate start = LocalDate.of(2026, 1, 1);
    LocalDate end = LocalDate.of(2026, 12, 31);
    StatsCriteria criteria = new StatsCriteria(
        Scope.LABELED_JOB, start, end, null, null, null);
    DashboardFilter filter = new DashboardFilter(PeriodType.YEAR, "2026", null, null, null);
    when(skillHeatMapper.countDistinctTags(criteria)).thenReturn(30L);
    when(skillHeatMapper.countNewTags(criteria)).thenReturn(4L);
    when(shortagePort.countShortage(filter)).thenReturn(2L);
    when(skillHeatMapper.countDistinctTagsByMonth(criteria))
        .thenReturn(List.of(MonthlyTagCount.of(1, 5), MonthlyTagCount.of(12, 8)));

    SkillHeatCardVO card = skillHeatCardService.skillHeat(filter);

    assertThat(card.distinctTagCount()).isEqualTo(30);
    assertThat(card.newTagCount()).isEqualTo(4);
    assertThat(card.shortageCount()).isEqualTo(2);
    assertThat(card.monthlyTrend()).hasSize(12);
    assertThat(card.monthlyTrend().get(0).label()).isEqualTo("2026-01");
    assertThat(card.monthlyTrend().get(0).count()).isEqualTo(5);
    assertThat(card.monthlyTrend().get(1).count()).isZero();
    assertThat(card.monthlyTrend().get(11).label()).isEqualTo("2026-12");
    assertThat(card.monthlyTrend().get(11).count()).isEqualTo(8);
  }

  @Test
  @DisplayName("AC-18 新增数=首次出现落在本期：新增查询使用本期时间范围（季度比上季度/年度比上一年度）")
  void newTagCountIsScopedToCurrentPeriod() {
    DashboardFilter filter =
        new DashboardFilter(PeriodType.QUARTER, "2026Q3", null, null, null);
    when(skillHeatMapper.countDistinctTags(any())).thenReturn(1L);
    when(skillHeatMapper.countNewTags(any())).thenReturn(1L);
    when(skillHeatMapper.countDistinctTagsByMonth(any())).thenReturn(List.of());

    skillHeatCardService.skillHeat(filter);

    ArgumentCaptor<StatsCriteria> captor = ArgumentCaptor.forClass(StatsCriteria.class);
    verify(skillHeatMapper).countNewTags(captor.capture());
    StatsCriteria criteria = captor.getValue();
    assertThat(criteria.scope()).isEqualTo(Scope.LABELED_JOB);
    assertThat(criteria.start()).isEqualTo(LocalDate.of(2026, 7, 1));
    assertThat(criteria.end()).isEqualTo(LocalDate.of(2026, 9, 30));
  }

  @Test
  @DisplayName("AC-18 紧缺项数：由课程标签快照端口按同一筛选条件提供，不由岗位数据推算")
  void shortageCountComesFromCoursePortWithSameFilter() {
    DashboardFilter filter =
        new DashboardFilter(PeriodType.YEAR, "2026", "上海市", "金融", "DATA_AI");
    when(skillHeatMapper.countDistinctTags(any())).thenReturn(1L);
    when(skillHeatMapper.countNewTags(any())).thenReturn(0L);
    when(skillHeatMapper.countDistinctTagsByMonth(any())).thenReturn(List.of());
    when(shortagePort.countShortage(filter)).thenReturn(9L);

    SkillHeatCardVO card = skillHeatCardService.skillHeat(filter);

    assertThat(card.shortageCount()).isEqualTo(9);
    verify(shortagePort).countShortage(filter);
  }

  @Test
  @DisplayName("AC-18 无已打标岗位/标签：紧缺数显式无法计算，不显示全部课程标签为紧缺")
  void shortageCountUnavailableWhenNoTaggedJobs() {
    DashboardFilter filter = new DashboardFilter(PeriodType.QUARTER, "2026Q4", null, null, null);
    when(skillHeatMapper.countDistinctTags(any())).thenReturn(0L);
    when(skillHeatMapper.countNewTags(any())).thenReturn(0L);
    when(skillHeatMapper.countDistinctTagsByMonth(any())).thenReturn(List.of());

    SkillHeatCardVO card = skillHeatCardService.skillHeat(filter);

    assertThat(card.shortageCount()).isNull();
    verify(shortagePort, org.mockito.Mockito.never()).countShortage(any());
  }
}
