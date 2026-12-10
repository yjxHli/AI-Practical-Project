package com.xjy.data.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.service.DashboardService;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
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
 * T156 岗位需求总量卡 API 测试。
 * Implements: spec.md#REQ-13、AC-15、AC-16、AC-17；plan.md#3.2 `/api/v1/dashboard/job-demand`。
 */
@DisplayName("岗位需求总量卡 API（REQ-13/AC-15~17）")
class JobDemandCardControllerTest {

  private DashboardService dashboardService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    dashboardService = mock(DashboardService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(
            new DashboardController(dashboardService,
                    mock(com.xjy.data.stats.EmergingWarningService.class),
                    mock(com.xjy.data.service.FilterOptionService.class)))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-15 季度筛选：返回去重岗位数、对上年同季度同比、对上一季度环比与微趋势")
  void quarterlyCardReturnsYoyAndPeriodOverPeriod() throws Exception {
    when(dashboardService.jobDemand(any())).thenReturn(new JobDemandCardVO(
        1200L,
        StatsCalculator.ChangeRate.computable(20.0),
        StatsCalculator.ChangeRate.computable(25.0),
        List.of(
            new JobDemandCardVO.TrendPoint("07-01", 40),
            new JobDemandCardVO.TrendPoint("07-02", 42)),
        "去重职位数"));

    mockMvc.perform(get("/api/v1/dashboard/job-demand")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q3")
            .param("region", "江苏省")
            .param("industry", "互联网")
            .param("jobFamily", "SOFTWARE_RD"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalJobs").value(1200))
        .andExpect(jsonPath("$.data.yoy.computable").value(true))
        .andExpect(jsonPath("$.data.yoy.percent").value(20.0))
        .andExpect(jsonPath("$.data.periodOverPeriod.percent").value(25.0))
        .andExpect(jsonPath("$.data.trend.length()").value(2))
        .andExpect(jsonPath("$.data.trend[0].label").value("07-01"))
        .andExpect(jsonPath("$.data.dataScopeLabel").value("去重职位数"));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(dashboardService).jobDemand(captor.capture());
    DashboardFilter filter = captor.getValue();
    assertThat(filter.periodType()).isEqualTo(PeriodType.QUARTER);
    assertThat(filter.periodValue()).isEqualTo("2026Q3");
    assertThat(filter.region()).isEqualTo("江苏省");
    assertThat(filter.industry()).isEqualTo("互联网");
    assertThat(filter.jobFamily()).isEqualTo("SOFTWARE_RD");
  }

  @Test
  @DisplayName("AC-16 年度筛选：同比对比上一年度、环比对比上一期")
  void yearlyCardReturnsYearlyComparison() throws Exception {
    when(dashboardService.jobDemand(any())).thenReturn(new JobDemandCardVO(
        800L,
        StatsCalculator.ChangeRate.computable(-20.0),
        StatsCalculator.ChangeRate.computable(-20.0),
        List.of(new JobDemandCardVO.TrendPoint("2026-01", 70)),
        "去重职位数"));

    mockMvc.perform(get("/api/v1/dashboard/job-demand")
            .param("periodType", "YEAR")
            .param("periodValue", "2026"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalJobs").value(800))
        .andExpect(jsonPath("$.data.yoy.percent").value(-20.0))
        .andExpect(jsonPath("$.data.periodOverPeriod.percent").value(-20.0));
  }

  @Test
  @DisplayName("AC-17 同期/上期无数据：返回无法计算标记，percent 为空且不显示 0%")
  void noBaseExplicitlyNotComputable() throws Exception {
    when(dashboardService.jobDemand(any())).thenReturn(new JobDemandCardVO(
        500L,
        StatsCalculator.ChangeRate.notComputable(),
        StatsCalculator.ChangeRate.notComputable(),
        List.of(),
        "去重职位数"));

    mockMvc.perform(get("/api/v1/dashboard/job-demand")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q3"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.yoy.computable").value(false))
        .andExpect(jsonPath("$.data.yoy.percent").isEmpty())
        .andExpect(jsonPath("$.data.periodOverPeriod.computable").value(false))
        .andExpect(jsonPath("$.data.periodOverPeriod.percent").isEmpty());
  }

  @Test
  @DisplayName("REQ-12 非法周期参数：显式 400（PARAM_INVALID）")
  void invalidPeriodIsRejected() throws Exception {
    mockMvc.perform(get("/api/v1/dashboard/job-demand")
            .param("periodType", "YEAR")
            .param("periodValue", "2026Q3"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("分析周期")));
  }
}
