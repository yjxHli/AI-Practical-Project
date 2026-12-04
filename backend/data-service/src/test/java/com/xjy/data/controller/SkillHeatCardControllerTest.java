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

import com.xjy.data.model.SkillHeatCardVO;
import com.xjy.data.service.SkillHeatCardService;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.web.GlobalExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * T158 技能标签热度卡 API 测试。
 * Implements: spec.md#REQ-14、AC-18、REQ-12、AC-14；plan.md#3.2 `/api/v1/dashboard/skill-heat`。
 */
@DisplayName("技能标签热度卡 API（REQ-14/AC-18）")
class SkillHeatCardControllerTest {

  private SkillHeatCardService skillHeatCardService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    skillHeatCardService = mock(SkillHeatCardService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(new SkillHeatCardController(skillHeatCardService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-18 季度筛选：返回去重标签数、较上季度新增数、紧缺项数与按 3 个月柱图")
  void quarterlyCardReturnsSkillHeatMetrics() throws Exception {
    when(skillHeatCardService.skillHeat(any())).thenReturn(new SkillHeatCardVO(
        42L,
        7L,
        5L,
        List.of(
            new SkillHeatCardVO.MonthlyTagPoint("2026-07", 10),
            new SkillHeatCardVO.MonthlyTagPoint("2026-08", 12),
            new SkillHeatCardVO.MonthlyTagPoint("2026-09", 20)), false));

    mockMvc.perform(get("/api/v1/dashboard/skill-heat")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q3")
            .param("region", "江苏省")
            .param("industry", "互联网")
            .param("jobFamily", "SOFTWARE_RD"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.distinctTagCount").value(42))
        .andExpect(jsonPath("$.data.newTagCount").value(7))
        .andExpect(jsonPath("$.data.shortageCount").value(5))
        .andExpect(jsonPath("$.data.monthlyTrend.length()").value(3))
        .andExpect(jsonPath("$.data.monthlyTrend[0].label").value("2026-07"))
        .andExpect(jsonPath("$.data.monthlyTrend[2].count").value(20));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(skillHeatCardService).skillHeat(captor.capture());
    DashboardFilter filter = captor.getValue();
    assertThat(filter.periodType()).isEqualTo(PeriodType.QUARTER);
    assertThat(filter.periodValue()).isEqualTo("2026Q3");
    assertThat(filter.region()).isEqualTo("江苏省");
    assertThat(filter.industry()).isEqualTo("互联网");
    assertThat(filter.jobFamily()).isEqualTo("SOFTWARE_RD");
  }

  @Test
  @DisplayName("AC-18 年度筛选：按 12 个月返回去重标签数量柱图")
  void yearlyCardReturnsTwelveMonthlyPoints() throws Exception {
    List<SkillHeatCardVO.MonthlyTagPoint> months = java.util.stream.IntStream.rangeClosed(1, 12)
        .mapToObj(month -> new SkillHeatCardVO.MonthlyTagPoint(
            String.format("2026-%02d", month), month))
        .toList();
    when(skillHeatCardService.skillHeat(any())).thenReturn(new SkillHeatCardVO(
        30L,
        4L,
        2L,
        months,
        false));

    mockMvc.perform(get("/api/v1/dashboard/skill-heat")
            .param("periodType", "YEAR")
            .param("periodValue", "2026"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.distinctTagCount").value(30))
        .andExpect(jsonPath("$.data.newTagCount").value(4))
        .andExpect(jsonPath("$.data.shortageCount").value(2))
        .andExpect(jsonPath("$.data.monthlyTrend.length()").value(12))
        .andExpect(jsonPath("$.data.monthlyTrend[0].label").value("2026-01"))
        .andExpect(jsonPath("$.data.monthlyTrend[11].label").value("2026-12"));
  }

  @Test
  @DisplayName("REQ-12 非法周期参数：显式 400（PARAM_INVALID）")
  void invalidPeriodIsRejected() throws Exception {
    mockMvc.perform(get("/api/v1/dashboard/skill-heat")
            .param("periodType", "YEAR")
            .param("periodValue", "2026Q3"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("分析周期")));
  }
}
