package com.xjy.data.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.data.model.JobTrendVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.JobTrendService;
import com.xjy.data.stats.StatsCalculator;
import com.xjy.data.stats.StatsCalculator.ChangeRate;
import com.xjy.web.GlobalExceptionHandler;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * T162 岗位需求趋势 API 契约测试（AC-35）：筛选与视图参数解析、VO 字段（含预测年份/不可用标注）。
 * 趋势口径由 JobTrendServiceTest 覆盖；本测试只验证 HTTP 契约与控制器装配。
 * Implements: spec.md#REQ-29、AC-35；plan.md#3.2 `/api/v1/dashboard/job-trend`、#1.2 UH-13。
 */
@DisplayName("岗位需求趋势 API（REQ-29/AC-35）")
class JobTrendControllerTest {

  private JobTrendService jobTrendService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    jobTrendService = mock(JobTrendService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(new JobTrendController(jobTrendService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-35 月视图：3 岗位族×12 月折线，悬浮较上月新增与环比，底部各族总量与同比")
  void ac35_monthViewReturnsContract() throws Exception {
    when(jobTrendService.jobTrend(any(), eq("month"))).thenReturn(monthView());

    mockMvc.perform(get("/api/v1/dashboard/job-trend")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q3")
            .param("region", "江苏省")
            .param("view", "month"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.view").value("month"))
        .andExpect(jsonPath("$.data.series.length()").value(3))
        .andExpect(jsonPath("$.data.series[0].jobFamily").value("SOFTWARE_RD"))
        .andExpect(jsonPath("$.data.series[0].points.length()").value(12))
        .andExpect(jsonPath("$.data.series[0].points[0].label").value("2025-10"))
        .andExpect(jsonPath("$.data.series[0].points[0].count").value(10))
        .andExpect(jsonPath("$.data.series[0].points[0].newJobs").value(2))
        .andExpect(jsonPath("$.data.series[0].points[0].periodOverPeriod.computable").value(true))
        .andExpect(jsonPath("$.data.series[0].points[0].periodOverPeriod.percent").value(25.0))
        .andExpect(jsonPath("$.data.series[0].points[0].predicted").value(false))
        .andExpect(jsonPath("$.data.series[0].points[0].available").value(true))
        .andExpect(jsonPath("$.data.series[1].points[11].count").value(5))
        .andExpect(jsonPath("$.data.series[1].points[11].newJobs").value(nullValue()))
        .andExpect(jsonPath("$.data.series[1].points[11].periodOverPeriod.computable").value(false))
        .andExpect(jsonPath("$.data.summaries.length()").value(3))
        .andExpect(jsonPath("$.data.summaries[0].jobFamily").value("SOFTWARE_RD"))
        .andExpect(jsonPath("$.data.summaries[0].total").value(100))
        .andExpect(jsonPath("$.data.summaries[0].yoy.computable").value(true))
        .andExpect(jsonPath("$.data.summaries[0].yoy.percent").value(25.0))
        .andExpect(jsonPath("$.data.summaries[2].jobFamily").value("TEST_OPS"))
        .andExpect(jsonPath("$.data.summaries[2].yoy.computable").value(false))
        .andExpect(jsonPath("$.data.summaries[2].yoy.percent").value(nullValue()));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(jobTrendService).jobTrend(captor.capture(), eq("month"));
    DashboardFilter filter = captor.getValue();
    assertThat(filter.periodType()).isEqualTo(PeriodType.QUARTER);
    assertThat(filter.periodValue()).isEqualTo("2026Q3");
    assertThat(filter.region()).isEqualTo("江苏省");
  }

  @Test
  @DisplayName("AC-35/UH-13 年视图：AI 推断失败年份 available=false 且 count=null，其余年份照常返回")
  void ac35_yearViewMarksAiUnavailableYear() throws Exception {
    when(jobTrendService.jobTrend(any(), eq("year"))).thenReturn(yearViewWithUnavailablePrediction());

    mockMvc.perform(get("/api/v1/dashboard/job-trend")
            .param("periodType", "YEAR")
            .param("periodValue", "2026")
            .param("view", "year"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.view").value("year"))
        .andExpect(jsonPath("$.data.series[0].points.length()").value(3))
        .andExpect(jsonPath("$.data.series[0].points[0].label").value("2024"))
        .andExpect(jsonPath("$.data.series[0].points[0].count").value(48))
        .andExpect(jsonPath("$.data.series[0].points[1].newJobs").value(12))
        .andExpect(jsonPath("$.data.series[0].points[2].label").value("2026"))
        .andExpect(jsonPath("$.data.series[0].points[2].predicted").value(true))
        .andExpect(jsonPath("$.data.series[0].points[2].available").value(false))
        .andExpect(jsonPath("$.data.series[0].points[2].count").value(nullValue()))
        .andExpect(jsonPath("$.data.series[0].points[2].periodOverPeriod.computable").value(false));
  }

  private static JobTrendVO monthView() {
    List<JobTrendVO.TrendPoint> softwareRd = new ArrayList<>();
    softwareRd.add(new JobTrendVO.TrendPoint("2025-10", 10L, 2L,
        ChangeRate.computable(25.0), false, true));
    softwareRd.add(new JobTrendVO.TrendPoint("2025-11", 12L, 2L,
        ChangeRate.computable(20.0), false, true));
    for (int index = 2; index < 12; index++) {
      softwareRd.add(new JobTrendVO.TrendPoint(
          String.format("2026-%02d", index - 1), 0L, null, ChangeRate.notComputable(), false, true));
    }

    List<JobTrendVO.TrendPoint> dataAi = new ArrayList<>();
    for (int index = 0; index < 11; index++) {
      dataAi.add(new JobTrendVO.TrendPoint(
          java.time.YearMonth.of(2025, 10).plusMonths(index).toString(),
          0L, null, ChangeRate.notComputable(), false, true));
    }
    dataAi.add(new JobTrendVO.TrendPoint(
        "2026-09", 5L, null, ChangeRate.notComputable(), false, true));

    List<JobTrendVO.FamilySeries> series = List.of(
        new JobTrendVO.FamilySeries("SOFTWARE_RD", softwareRd),
        new JobTrendVO.FamilySeries("DATA_AI", dataAi),
        new JobTrendVO.FamilySeries("TEST_OPS", List.of()));

    List<JobTrendVO.FamilySummary> summaries = List.of(
        new JobTrendVO.FamilySummary("SOFTWARE_RD", 100L, StatsCalculator.yoy(100, 80L)),
        new JobTrendVO.FamilySummary("DATA_AI", 50L, StatsCalculator.yoy(50, 40L)),
        new JobTrendVO.FamilySummary("TEST_OPS", 30L, StatsCalculator.yoy(30, 0L)));
    return new JobTrendVO("month", series, summaries, "去重有效职位数");
  }

  private static JobTrendVO yearViewWithUnavailablePrediction() {
    List<JobTrendVO.TrendPoint> softwareRd = List.of(
        new JobTrendVO.TrendPoint("2024", 48L, null, ChangeRate.notComputable(), false, true),
        new JobTrendVO.TrendPoint("2025", 60L, 12L, ChangeRate.computable(25.0), false, true),
        new JobTrendVO.TrendPoint("2026", null, null, ChangeRate.notComputable(), true, false));
    List<JobTrendVO.FamilySeries> series = List.of(
        new JobTrendVO.FamilySeries("SOFTWARE_RD", softwareRd),
        new JobTrendVO.FamilySeries("DATA_AI", softwareRd),
        new JobTrendVO.FamilySeries("TEST_OPS", softwareRd));
    return new JobTrendVO("year", series, List.of(), "去重有效职位数");
  }
}
