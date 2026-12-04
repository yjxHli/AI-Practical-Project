package com.xjy.data.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.data.model.JobStructureVO;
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
 * T223 岗位需求结构 API 契约测试（AC-42）：组合图/城市 TOP6/明细（含紧缺指数）的 HTTP 契约。
 * 紧缺指数公式、阈值与下钻由 JobStructureServiceTest 覆盖；本测试只验证控制器装配与响应字段。
 * Implements: spec.md#REQ-41、AC-42；plan.md#3.2 `/api/v1/analysis/job-structure`。
 */
@DisplayName("岗位需求结构 API（REQ-41/AC-42）")
class JobStructureControllerTest {

  private JobStructureService jobStructureService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    jobStructureService = mock(JobStructureService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(
            new AnalysisController(mock(AnalysisKpiService.class), jobStructureService,
                mock(SkillTrendService.class), mock(SkillJobMatrixService.class)))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-42 返回季度组合图、城市 TOP6 与含紧缺指数/状态标签的岗位明细")
  void ac42_returnsComboCityAndJobsWithScarcity() throws Exception {
    when(jobStructureService.jobStructure(any(), any(), any(), any())).thenReturn(
        new JobStructureVO(
            new JobStructureVO.SalaryCombo(List.of(
                new JobStructureVO.QuarterPoint("2026Q1", 100L, 50000.0),
                new JobStructureVO.QuarterPoint("2026Q2", 80L, 60000.0),
                new JobStructureVO.QuarterPoint("2026Q3", 120L, null),
                new JobStructureVO.QuarterPoint("2026Q4", 0L, null))),
            new JobStructureVO.CityDistribution(
                List.of(
                    new JobStructureVO.CityShare("上海", 100L, 58.8),
                    new JobStructureVO.CityShare("杭州", 50L, 29.4)),
                "上海", "杭州", 25.0, "上海", 21600.0),
            List.of(new JobStructureVO.JobStructureItem(
                "Java开发", 100L, StatsCalculator.ChangeRate.computable(25.0),
                20000.0, List.of("Java", "Spring"),
                List.of(new JobStructureVO.CoreSkill(1L, "Java"),
                    new JobStructureVO.CoreSkill(2L, "Spring")),
                82.2, "紧缺")),
            "去重有效职位数"));

    mockMvc.perform(get("/api/v1/analysis/job-structure")
            .param("periodType", "YEAR")
            .param("periodValue", "2026")
            .param("region", "江苏省")
            .param("industry", "互联网")
            .param("jobFamily", "SOFTWARE_RD")
            .param("scarcityThreshold", "55")
            .param("jobName", "Java开发")
            .param("skillTagId", "7"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.combo.quarters.length()").value(4))
        .andExpect(jsonPath("$.data.combo.quarters[0].label").value("2026Q1"))
        .andExpect(jsonPath("$.data.combo.quarters[0].jobCount").value(100))
        .andExpect(jsonPath("$.data.combo.quarters[0].avgSalary").value(50000.0))
        .andExpect(jsonPath("$.data.cityDistribution.topCities.length()").value(2))
        .andExpect(jsonPath("$.data.cityDistribution.topCities[0].city").value("上海"))
        .andExpect(jsonPath("$.data.cityDistribution.topCities[0].sharePercent").value(58.8))
        .andExpect(jsonPath("$.data.cityDistribution.highestDemandCity").value("上海"))
        .andExpect(jsonPath("$.data.cityDistribution.highestGrowthCity").value("杭州"))
        .andExpect(jsonPath("$.data.cityDistribution.highestGrowthPercent").value(25.0))
        .andExpect(jsonPath("$.data.cityDistribution.highestSalaryCity").value("上海"))
        .andExpect(jsonPath("$.data.cityDistribution.highestSalary").value(21600.0))
        .andExpect(jsonPath("$.data.jobs[0].jobName").value("Java开发"))
        .andExpect(jsonPath("$.data.jobs[0].demandCount").value(100))
        .andExpect(jsonPath("$.data.jobs[0].yoy.percent").value(25.0))
        .andExpect(jsonPath("$.data.jobs[0].avgSalary").value(20000.0))
        .andExpect(jsonPath("$.data.jobs[0].coreSkills[0]").value("Java"))
        .andExpect(jsonPath("$.data.jobs[0].coreSkillTags[0].tagId").value(1))
        .andExpect(jsonPath("$.data.jobs[0].coreSkillTags[0].tagName").value("Java"))
        .andExpect(jsonPath("$.data.jobs[0].scarcityIndex").value(82.2))
        .andExpect(jsonPath("$.data.jobs[0].scarcityStatus").value("紧缺"))
        .andExpect(jsonPath("$.data.dataScopeLabel").value("去重有效职位数"));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(jobStructureService).jobStructure(captor.capture(), eq(55.0), eq("Java开发"), eq(7L));
    DashboardFilter filter = captor.getValue();
    assertThat(filter.periodType()).isEqualTo(PeriodType.YEAR);
    assertThat(filter.periodValue()).isEqualTo("2026");
    assertThat(filter.region()).isEqualTo("江苏省");
    assertThat(filter.jobFamily()).isEqualTo("SOFTWARE_RD");
  }

  @Test
  @DisplayName("REQ-12 非法周期参数：显式 400（PARAM_INVALID）")
  void invalidPeriodIsRejected() throws Exception {
    mockMvc.perform(get("/api/v1/analysis/job-structure")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("分析周期")));
  }
}
