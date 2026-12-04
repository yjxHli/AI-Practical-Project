package com.xjy.data.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.data.model.SkillRankingVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.SkillRankingService;
import com.xjy.web.GlobalExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * T166 技能热度排行 API 契约测试（AC-96）：筛选与 TopN 参数解析、VO 字段。
 * 得分与排序口径由 SkillRankingServiceTest 覆盖；本测试只验证控制器装配与响应字段。
 * Implements: spec.md#REQ-32、AC-96；plan.md#3.2 `/api/v1/dashboard/skill-ranking`。
 */
@DisplayName("技能热度排行 API（REQ-32/AC-96）")
class SkillRankingControllerTest {

  private SkillRankingService skillRankingService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    skillRankingService = mock(SkillRankingService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(new SkillRankingController(skillRankingService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-96 返回综合得分、增长率、新晋标签与满分 100 进度条所需字段")
  void ac96_returnsRankingContract() throws Exception {
    when(skillRankingService.ranking(any(), eq(2))).thenReturn(new SkillRankingVO(
        List.of(
            new SkillRankingVO.RankingItem(1, 1L, "Java", 100, 100.0, 92.5, false),
            new SkillRankingVO.RankingItem(2, 2L, "Python", 50, 0.0, 35.0, true)),
        2,
        8));

    mockMvc.perform(get("/api/v1/dashboard/skill-ranking")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q3")
            .param("region", "江苏省")
            .param("industry", "互联网")
            .param("jobFamily", "SOFTWARE_RD")
            .param("topN", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.topN").value(2))
        .andExpect(jsonPath("$.data.totalTags").value(8))
        .andExpect(jsonPath("$.data.items.length()").value(2))
        .andExpect(jsonPath("$.data.items[0].rank").value(1))
        .andExpect(jsonPath("$.data.items[0].tagName").value("Java"))
        .andExpect(jsonPath("$.data.items[0].heatScore").value(92.5))
        .andExpect(jsonPath("$.data.items[0].growthRatePercent").value(100.0))
        .andExpect(jsonPath("$.data.items[0].isNew").value(false))
        .andExpect(jsonPath("$.data.items[1].tagName").value("Python"))
        .andExpect(jsonPath("$.data.items[1].isNew").value(true));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(skillRankingService).ranking(captor.capture(), eq(2));
    DashboardFilter filter = captor.getValue();
    assertThat(filter.periodType()).isEqualTo(PeriodType.QUARTER);
    assertThat(filter.periodValue()).isEqualTo("2026Q3");
    assertThat(filter.region()).isEqualTo("江苏省");
  }
}
