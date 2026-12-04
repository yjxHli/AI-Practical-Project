package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xjy.data.client.AiClient;
import com.xjy.data.mapper.JobTrendMapper;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.model.JobFamilyMonthlyCount;
import com.xjy.data.model.JobTrendVO;
import com.xjy.data.model.PredictYearsVO;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import feign.FeignException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * T162 岗位需求趋势口径测试（AC-35/UH-13）：3 岗位族多折线=月度有效职位数（存量），
 * 月视图 12 点、年视图 3 点；末年无数据时由 AI 推断并标注，失败显式不可用；
 * 悬浮=较上一期新增与环比；底部=各族当期总量+同比增速（无法计算显式标注）。
 * Implements: spec.md#REQ-29、AC-35、INV-06、INV-09；plan.md#3.2、#5.2 ③、#1.2 UH-13。
 */
@DisplayName("JobTrendService 岗位需求趋势（AC-35/UH-13）")
class JobTrendServiceTest {

  private JobTrendMapper jobTrendMapper;
  private StatsMapper statsMapper;
  private AiClient aiClient;
  private JobTrendService jobTrendService;

  @BeforeEach
  void setUp() {
    jobTrendMapper = mock(JobTrendMapper.class);
    statsMapper = mock(StatsMapper.class);
    aiClient = mock(AiClient.class);
    jobTrendService = new JobTrendService(jobTrendMapper, statsMapper, aiClient);
    stubSummaryCounts();
  }

  @Test
  @DisplayName("AC-35 月视图：3 岗位族×近 12 月存量折线，悬浮=较上月新增数与环比%")
  void ac35_monthViewReturnsTwelveMonthlyPointsPerFamily() {
    when(jobTrendMapper.countEffectiveJobsByFamilyAndMonth(any())).thenReturn(List.of(
        JobFamilyMonthlyCount.of("SOFTWARE_RD", 2025, 9, 8),
        JobFamilyMonthlyCount.of("SOFTWARE_RD", 2025, 10, 10),
        JobFamilyMonthlyCount.of("SOFTWARE_RD", 2025, 11, 12),
        JobFamilyMonthlyCount.of("DATA_AI", 2026, 9, 5)));

    JobTrendVO result = jobTrendService.jobTrend(filter(PeriodType.QUARTER, "2026Q3"), "month");

    assertThat(result.view()).isEqualTo("month");
    assertThat(result.series()).hasSize(4);

    JobTrendVO.FamilySeries softwareRd = result.series().get(0);
    assertThat(softwareRd.jobFamily()).isEqualTo("SOFTWARE_RD");
    assertThat(softwareRd.points()).hasSize(12);

    JobTrendVO.TrendPoint first = softwareRd.points().get(0);
    assertThat(first.label()).isEqualTo("2025-10");
    assertThat(first.count()).isEqualTo(10);
    assertThat(first.newJobs()).isEqualTo(2);
    assertThat(first.periodOverPeriod().computable()).isTrue();
    assertThat(first.periodOverPeriod().percent()).isEqualTo(25.0);
    assertThat(first.predicted()).isFalse();
    assertThat(first.available()).isTrue();
    assertThat(softwareRd.points().get(1).label()).isEqualTo("2025-11");
    assertThat(softwareRd.points().get(1).newJobs()).isEqualTo(2);
    assertThat(softwareRd.points().get(11).label()).isEqualTo("2026-09");

    JobTrendVO.TrendPoint dataAiLast = result.series().get(1).points().get(11);
    assertThat(dataAiLast.count()).isEqualTo(5);
    assertThat(dataAiLast.newJobs()).isNull();
    assertThat(dataAiLast.periodOverPeriod().computable()).isFalse();

    assertThat(result.summaries()).hasSize(4);
    assertThat(result.summaries().get(0).jobFamily()).isEqualTo("SOFTWARE_RD");
    assertThat(result.summaries().get(0).total()).isEqualTo(100);
    assertThat(result.summaries().get(0).yoy().computable()).isTrue();
    assertThat(result.summaries().get(0).yoy().percent()).isEqualTo(25.0);
    assertThat(result.summaries().get(2).jobFamily()).isEqualTo("TEST_OPS");
    assertThat(result.summaries().get(2).yoy().computable()).isFalse();
    assertThat(result.summaries().get(2).yoy().percent()).isNull();

    ArgumentCaptor<StatsCriteria> captor = ArgumentCaptor.forClass(StatsCriteria.class);
    verify(jobTrendMapper).countEffectiveJobsByFamilyAndMonth(captor.capture());
    StatsCriteria criteria = captor.getValue();
    assertThat(criteria.scope()).isEqualTo(StatsQueryPolicy.Scope.EFFECTIVE_JOB);
    assertThat(criteria.start()).isEqualTo(LocalDate.of(2025, 9, 1));
    assertThat(criteria.end()).isEqualTo(LocalDate.of(2026, 9, 30));
  }

  @Test
  @DisplayName("AC-35 年视图：近 3 年按年展示，最新年份无数据时由 AI 推断并标注")
  void ac35_yearViewAnnotatesAiPredictedYear() {
    when(jobTrendMapper.countEffectiveJobsByFamilyAndMonth(any())).thenReturn(yearlyRows());
    when(aiClient.predictYears(any()))
        .thenReturn(new PredictYearsVO(999.0, true, "基于最近3个月移动平均外推12个月合计"));

    JobTrendVO result = jobTrendService.jobTrend(filter(PeriodType.YEAR, "2026"), "year");

    assertThat(result.view()).isEqualTo("year");
    assertThat(result.series()).hasSize(4);
    List<JobTrendVO.TrendPoint> softwareRd = result.series().get(0).points();
    assertThat(softwareRd).hasSize(3);
    assertThat(softwareRd.get(0).label()).isEqualTo("2024");
    assertThat(softwareRd.get(0).count()).isEqualTo(48);
    assertThat(softwareRd.get(0).predicted()).isFalse();
    assertThat(softwareRd.get(1).label()).isEqualTo("2025");
    assertThat(softwareRd.get(1).count()).isEqualTo(60);
    assertThat(softwareRd.get(1).newJobs()).isEqualTo(12);
    assertThat(softwareRd.get(1).periodOverPeriod().percent()).isEqualTo(25.0);

    JobTrendVO.TrendPoint predicted = softwareRd.get(2);
    assertThat(predicted.label()).isEqualTo("2026");
    assertThat(predicted.predicted()).isTrue();
    assertThat(predicted.available()).isTrue();
    assertThat(predicted.count()).isEqualTo(999);

    JobTrendVO.TrendPoint testOpsPredicted = result.series().get(2).points().get(2);
    assertThat(testOpsPredicted.predicted()).isTrue();
    assertThat(testOpsPredicted.available()).isFalse();
    assertThat(testOpsPredicted.count()).isNull();

    verify(aiClient, times(2)).predictYears(any());
  }

  @Test
  @DisplayName("AC-35/UH-13 AI 推断失败：该年份显式标注不可用，其余年份照常展示")
  void ac35_aiPredictionFailureMarksYearUnavailable() {
    when(jobTrendMapper.countEffectiveJobsByFamilyAndMonth(any())).thenReturn(yearlyRows());
    when(aiClient.predictYears(any())).thenThrow(mock(FeignException.class));

    JobTrendVO result = jobTrendService.jobTrend(filter(PeriodType.YEAR, "2026"), "year");

    assertThat(result.series().get(0).points().get(0).count()).isEqualTo(48);
    JobTrendVO.TrendPoint predicted = result.series().get(0).points().get(2);
    assertThat(predicted.predicted()).isTrue();
    assertThat(predicted.available()).isFalse();
    assertThat(predicted.count()).isNull();
    assertThat(predicted.newJobs()).isNull();
    assertThat(predicted.periodOverPeriod().computable()).isFalse();
  }

  @Test
  @DisplayName("REQ-29 非法视图参数：显式 PARAM_INVALID")
  void invalidViewIsRejected() {
    assertThatThrownBy(() -> jobTrendService.jobTrend(filter(PeriodType.YEAR, "2026"), "week"))
        .isInstanceOfSatisfying(ApiException.class, ex -> {
          assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
          assertThat(ex.getMessage()).contains("view");
        });
  }

  /** 2024/2025 实际数据，2026 无数据 → 最新年份为 AI 预测年份。TEST_OPS 仅 2024 有数据。 */
  private static List<JobFamilyMonthlyCount> yearlyRows() {
    List<JobFamilyMonthlyCount> rows = new ArrayList<>();
    rows.add(JobFamilyMonthlyCount.of("SOFTWARE_RD", 2024, 6, 48));
    rows.add(JobFamilyMonthlyCount.of("DATA_AI", 2024, 6, 24));
    rows.add(JobFamilyMonthlyCount.of("TEST_OPS", 2024, 6, 6));
    for (int month = 1; month <= 12; month++) {
      rows.add(JobFamilyMonthlyCount.of("SOFTWARE_RD", 2025, month, 5));
      rows.add(JobFamilyMonthlyCount.of("DATA_AI", 2025, month, 2));
    }
    return rows;
  }

  /** 底部三卡：各族当期总量与上年同期（TEST_OPS 同期为 0 → 同比无法计算）。 */
  private void stubSummaryCounts() {
    when(statsMapper.countJobs(any())).thenAnswer(invocation -> {
      StatsCriteria criteria = invocation.getArgument(0);
      boolean currentYear = criteria.start().getYear() == 2026;
      return switch (criteria.jobFamily()) {
        case "SOFTWARE_RD" -> currentYear ? 100L : 80L;
        case "DATA_AI" -> currentYear ? 50L : 40L;
        case "TEST_OPS" -> currentYear ? 30L : 0L;
        default -> 0L;
      };
    });
  }

  private static DashboardFilter filter(PeriodType type, String value) {
    return new DashboardFilter(type, value, null, null, null);
  }
}
