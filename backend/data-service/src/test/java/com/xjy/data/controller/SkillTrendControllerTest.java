package com.xjy.data.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.data.model.SkillTrendVO;
import com.xjy.data.stats.AnalysisKpiService;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.JobStructureService;
import com.xjy.data.stats.SkillJobMatrixService;
import com.xjy.data.stats.SkillTrendService;
import com.xjy.web.GlobalExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * T225 技能热度趋势 API 契约测试（AC-43）：折线/统计/明细（含课程覆盖率与更新提示）的 HTTP 契约。
 * 口径与课程侧降级由 SkillTrendServiceTest 覆盖；本测试只验证控制器装配与响应字段。
 * Implements: spec.md#REQ-42、AC-43；plan.md#3.2 `/api/v1/analysis/skill-trend`。
 */
@DisplayName("技能热度趋势 API（REQ-42/AC-43）")
class SkillTrendControllerTest {

  private SkillTrendService skillTrendService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    skillTrendService = mock(SkillTrendService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(new AnalysisController(
            mock(AnalysisKpiService.class), mock(JobStructureService.class), skillTrendService,
            mock(SkillJobMatrixService.class)))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-43 返回核心技能季度折线、升降统计与含课程覆盖率/更新提示的明细")
  void ac43_returnsSeriesSummaryAndDetails() throws Exception {
    when(skillTrendService.skillTrend(any())).thenReturn(new SkillTrendVO(
        List.of(new SkillTrendVO.SkillSeries(1L, "Java", List.of(
            new SkillTrendVO.QuarterPoint("2026Q1", 75.0),
            new SkillTrendVO.QuarterPoint("2026Q2", null),
            new SkillTrendVO.QuarterPoint("2026Q3", 90.0),
            new SkillTrendVO.QuarterPoint("2026Q4", null)))),
        new SkillTrendVO.Summary(35.8, 1L, 1L, 3L),
        List.of(new SkillTrendVO.SkillDetail(1L, "Java", 67.5, 25.0, false, 4L,
            List.of("Java开发", "后端开发", "架构师"), "课程补强",
            "课程已覆盖但岗位需求上升，建议补强课程内容")),
        "去重有效职位数"));

    mockMvc.perform(get("/api/v1/analysis/skill-trend")
            .param("periodType", "YEAR")
            .param("periodValue", "2026")
            .param("region", "江苏省")
            .param("industry", "互联网")
            .param("jobFamily", "SOFTWARE_RD"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.series.length()").value(1))
        .andExpect(jsonPath("$.data.series[0].tagName").value("Java"))
        .andExpect(jsonPath("$.data.series[0].points.length()").value(4))
        .andExpect(jsonPath("$.data.series[0].points[0].label").value("2026Q1"))
        .andExpect(jsonPath("$.data.series[0].points[0].heatIndex").value(75.0))
        .andExpect(jsonPath("$.data.series[0].points[1].heatIndex").value(nullValue()))
        .andExpect(jsonPath("$.data.summary.avgHeatIndex").value(35.8))
        .andExpect(jsonPath("$.data.summary.risingTagCount").value(1))
        .andExpect(jsonPath("$.data.summary.fallingTagCount").value(1))
        .andExpect(jsonPath("$.data.summary.distinctTagCount").value(3))
        .andExpect(jsonPath("$.data.details[0].heatIndex").value(67.5))
        .andExpect(jsonPath("$.data.details[0].yoy").value(25.0))
        .andExpect(jsonPath("$.data.details[0].relatedJobCount").value(4))
        .andExpect(jsonPath("$.data.details[0].mainJobs.length()").value(3))
        .andExpect(jsonPath("$.data.details[0].courseCoverage").value("课程补强"))
        .andExpect(jsonPath("$.data.details[0].updateHint")
            .value("课程已覆盖但岗位需求上升，建议补强课程内容"))
        .andExpect(jsonPath("$.data.dataScopeLabel").value("去重有效职位数"));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(skillTrendService).skillTrend(captor.capture());
    DashboardFilter filter = captor.getValue();
    org.assertj.core.api.Assertions.assertThat(filter.periodType())
        .isEqualTo(PeriodType.YEAR);
    org.assertj.core.api.Assertions.assertThat(filter.periodValue()).isEqualTo("2026");
    org.assertj.core.api.Assertions.assertThat(filter.region()).isEqualTo("江苏省");
    org.assertj.core.api.Assertions.assertThat(filter.jobFamily()).isEqualTo("SOFTWARE_RD");
  }

  @Test
  @DisplayName("周期取值非法：显式 400，不进入统计")
  void invalidPeriodReturns400() throws Exception {
    mockMvc.perform(get("/api/v1/analysis/skill-trend")
            .param("periodType", "YEAR")
            .param("periodValue", "2026Q9"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("分析周期取值与类型不匹配")));
  }
}
