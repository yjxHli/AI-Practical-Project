package com.xjy.data.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.model.DailyJobCount;
import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.stats.DashboardCache;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.StatsCriteria;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T156 岗位需求总量卡口径测试（时间归属=招聘需求发布时间）。
 * Implements: spec.md#REQ-13、AC-15、AC-16、AC-17、INV-06；plan.md#3.2、#5.2。
 */
@DisplayName("DashboardService 岗位需求总量卡（AC-15~17）")
class DashboardServiceTest {

  private StatsMapper statsMapper;
  private DashboardService dashboardService;

  @BeforeEach
  void setUp() {
    statsMapper = mock(StatsMapper.class);
    DashboardCache dashboardCache = mock(DashboardCache.class);
    when(dashboardCache.<JobDemandCardVO>getOrLoad(org.mockito.ArgumentMatchers.anyString(),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
        .thenAnswer(invocation -> ((java.util.function.Supplier<?>) invocation.getArgument(4)).get());
    dashboardService = new DashboardService(statsMapper, dashboardCache);
  }

  @Test
  @DisplayName("AC-15 季度：同比对比上年同季度、环比对比上一季度，时间按发布时间归属")
  void quarterlyComparisonsUsePublishedDateRange() {
    LocalDate start = LocalDate.of(2026, 7, 1);
    LocalDate end = LocalDate.of(2026, 9, 30);
    when(statsMapper.countJobs(filtered(start, end))).thenReturn(1200L);
    when(statsMapper.countJobs(filtered(start.minusYears(1), end.minusYears(1))))
        .thenReturn(1000L);
    when(statsMapper.countJobs(filtered(start.minusMonths(3), end.minusMonths(3))))
        .thenReturn(960L);
    when(statsMapper.countByPublishDate(filtered(start, end)))
        .thenReturn(List.of(
            DailyJobCount.of(LocalDate.of(2026, 7, 1), 40),
            DailyJobCount.of(LocalDate.of(2026, 9, 30), 2)));

    JobDemandCardVO card = dashboardService.jobDemand(
        new DashboardFilter(PeriodType.QUARTER, "2026Q3", "江苏省", "互联网", "SOFTWARE_RD"));

    assertThat(card.totalJobs()).isEqualTo(1200);
    assertThat(card.yoy().computable()).isTrue();
    assertThat(card.yoy().percent()).isCloseTo(20.0, org.assertj.core.api.Assertions.within(1e-9));
    assertThat(card.periodOverPeriod().percent())
        .isCloseTo(25.0, org.assertj.core.api.Assertions.within(1e-9));
    assertThat(card.dataScopeLabel()).isEqualTo("去重职位数");
  }

  @Test
  @DisplayName("AC-15 季度微趋势：按天返回季度内全部日期，缺失日期补 0")
  void quarterlyTrendIsDailyWithZeroFill() {
    LocalDate start = LocalDate.of(2026, 7, 1);
    LocalDate end = LocalDate.of(2026, 9, 30);
    when(statsMapper.countJobs(criteria(start, end))).thenReturn(10L);
    when(statsMapper.countJobs(criteria(start.minusYears(1), end.minusYears(1))))
        .thenReturn(10L);
    when(statsMapper.countJobs(criteria(start.minusMonths(3), end.minusMonths(3))))
        .thenReturn(10L);
    when(statsMapper.countByPublishDate(criteria(start, end)))
        .thenReturn(List.of(
            DailyJobCount.of(LocalDate.of(2026, 7, 1), 5),
            DailyJobCount.of(LocalDate.of(2026, 9, 30), 2)));

    JobDemandCardVO card = dashboardService.jobDemand(
        new DashboardFilter(PeriodType.QUARTER, "2026Q3", null, null, null));

    assertThat(card.trend()).hasSize(92);
    assertThat(card.trend().get(0).label()).isEqualTo("07-01");
    assertThat(card.trend().get(0).count()).isEqualTo(5);
    assertThat(card.trend().get(1).count()).isZero();
    assertThat(card.trend().get(91).label()).isEqualTo("09-30");
    assertThat(card.trend().get(91).count()).isEqualTo(2);
  }

  @Test
  @DisplayName("AC-16 年度：同比对比上一年度、环比对比上一期（上一年度）")
  void yearlyComparisonsUsePreviousYear() {
    LocalDate start = LocalDate.of(2026, 1, 1);
    LocalDate end = LocalDate.of(2026, 12, 31);
    when(statsMapper.countJobs(criteria(start, end))).thenReturn(800L);
    when(statsMapper.countJobs(criteria(start.minusYears(1), end.minusYears(1))))
        .thenReturn(1000L);
    when(statsMapper.countByPublishDate(criteria(start, end)))
        .thenReturn(List.of(DailyJobCount.of(LocalDate.of(2026, 1, 15), 70)));

    JobDemandCardVO card = dashboardService.jobDemand(
        new DashboardFilter(PeriodType.YEAR, "2026", null, null, null));

    assertThat(card.totalJobs()).isEqualTo(800);
    assertThat(card.yoy().percent())
        .isCloseTo(-20.0, org.assertj.core.api.Assertions.within(1e-9));
    assertThat(card.periodOverPeriod().percent())
        .isCloseTo(-20.0, org.assertj.core.api.Assertions.within(1e-9));
  }

  @Test
  @DisplayName("AC-16 年度微趋势：按月聚合为 12 个点，缺失月份补 0")
  void yearlyTrendIsMonthlyWithZeroFill() {
    LocalDate start = LocalDate.of(2026, 1, 1);
    LocalDate end = LocalDate.of(2026, 12, 31);
    when(statsMapper.countJobs(criteria(start, end))).thenReturn(9L);
    when(statsMapper.countJobs(criteria(start.minusYears(1), end.minusYears(1))))
        .thenReturn(9L);
    when(statsMapper.countByPublishDate(criteria(start, end)))
        .thenReturn(List.of(
            DailyJobCount.of(LocalDate.of(2026, 1, 15), 3),
            DailyJobCount.of(LocalDate.of(2026, 1, 20), 2),
            DailyJobCount.of(LocalDate.of(2026, 3, 1), 4)));

    JobDemandCardVO card = dashboardService.jobDemand(
        new DashboardFilter(PeriodType.YEAR, "2026", null, null, null));

    assertThat(card.trend()).hasSize(12);
    assertThat(card.trend().get(0).label()).isEqualTo("2026-01");
    assertThat(card.trend().get(0).count()).isEqualTo(5);
    assertThat(card.trend().get(1).count()).isZero();
    assertThat(card.trend().get(2).count()).isEqualTo(4);
  }

  @Test
  @DisplayName("AC-17 同期/上期无数据：同比与环比均标记无法计算，不产生 0%")
  void noBaseIsNotComputable() {
    LocalDate start = LocalDate.of(2026, 7, 1);
    LocalDate end = LocalDate.of(2026, 9, 30);
    when(statsMapper.countJobs(criteria(start, end))).thenReturn(500L);
    when(statsMapper.countJobs(criteria(start.minusYears(1), end.minusYears(1))))
        .thenReturn(0L);
    when(statsMapper.countJobs(criteria(start.minusMonths(3), end.minusMonths(3))))
        .thenReturn(0L);
    when(statsMapper.countByPublishDate(criteria(start, end))).thenReturn(List.of());

    JobDemandCardVO card = dashboardService.jobDemand(
        new DashboardFilter(PeriodType.QUARTER, "2026Q3", null, null, null));

    assertThat(card.totalJobs()).isEqualTo(500);
    assertThat(card.yoy().computable()).isFalse();
    assertThat(card.yoy().percent()).isNull();
    assertThat(card.periodOverPeriod().computable()).isFalse();
    assertThat(card.periodOverPeriod().percent()).isNull();
  }

  @Test
  @DisplayName("AC-14 年度筛选组合：区域/行业/岗位族进入全部统计查询（含同比、环比与微趋势）")
  void filterDimensionsPropagateToAllStatQueries() {
    LocalDate start = LocalDate.of(2026, 1, 1);
    LocalDate end = LocalDate.of(2026, 12, 31);
    StatsCriteria current = filtered(start, end);
    StatsCriteria lastYear = filtered(start.minusYears(1), end.minusYears(1));
    when(statsMapper.countJobs(current)).thenReturn(300L);
    when(statsMapper.countJobs(lastYear)).thenReturn(250L);
    when(statsMapper.countByPublishDate(current))
        .thenReturn(List.of(DailyJobCount.of(LocalDate.of(2026, 3, 1), 12)));

    JobDemandCardVO card = dashboardService.jobDemand(
        new DashboardFilter(PeriodType.YEAR, "2026", "江苏省", "互联网", "SOFTWARE_RD"));

    assertThat(card.totalJobs()).isEqualTo(300);
    verify(statsMapper, atLeastOnce()).countJobs(current);
    verify(statsMapper, atLeastOnce()).countJobs(lastYear);
    verify(statsMapper, atLeastOnce()).countByPublishDate(current);
  }

  private static StatsCriteria criteria(LocalDate start, LocalDate end) {
    return new StatsCriteria(Scope.TOTAL, start, end, null, null, null);
  }

  private static StatsCriteria filtered(LocalDate start, LocalDate end) {
    return new StatsCriteria(Scope.TOTAL, start, end, "江苏省", "互联网", "SOFTWARE_RD");
  }
}
