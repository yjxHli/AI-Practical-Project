package com.xjy.data.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.data.model.MatrixVO;
import com.xjy.data.stats.AnalysisKpiService;
import com.xjy.data.stats.DashboardFilter;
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
 * T227 技能-岗位关联 API 契约测试（AC-44）：矩阵/洞察/能力组合的 HTTP 契约与筛选透传。
 * 口径与层级规则由 SkillJobMatrixServiceTest 覆盖；本测试只验证控制器装配与响应字段。
 * Implements: spec.md#REQ-43、AC-44；plan.md#3.2 `/api/v1/analysis/skill-job-matrix`。
 */
@DisplayName("技能-岗位关联 API（REQ-43/AC-44）")
class SkillJobMatrixControllerTest {

  private SkillJobMatrixService skillJobMatrixService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    skillJobMatrixService = mock(SkillJobMatrixService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(new AnalysisController(
            mock(AnalysisKpiService.class), mock(JobStructureService.class),
            mock(SkillTrendService.class), skillJobMatrixService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-44 返回 0-1 矩阵、三类洞察与能力组合（含层级与建设建议）")
  void ac44_returnsMatrixInsightsAndCombinations() throws Exception {
    when(skillJobMatrixService.matrix(any())).thenReturn(new MatrixVO(
        List.of(new MatrixVO.SkillRef(1L, "Java"), new MatrixVO.SkillRef(2L, "Python")),
        List.of("Java开发", "数据开发"),
        List.of(new MatrixVO.MatrixRow(1L, "Java", List.of(0.8, 0.2))),
        List.of(new MatrixVO.Insight("PAIR-1-2", "最强技能组合", "Java + Python",
            "两者在 7 个岗位中共同出现，关联度 0.70")),
        List.of(new MatrixVO.AbilityCombination(1L, 2L, "Java + Python",
            List.of("Java开发"), 0.7, 35.0, "核心能力",
            "建议作为核心能力纳入课程体系，强化综合实训")),
        "去重有效职位数"));

    mockMvc.perform(get("/api/v1/analysis/skill-job-matrix")
            .param("periodType", "YEAR")
            .param("periodValue", "2026")
            .param("region", "江苏省")
            .param("industry", "互联网")
            .param("jobFamily", "SOFTWARE_RD"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.skills.length()").value(2))
        .andExpect(jsonPath("$.data.skills[0].tagName").value("Java"))
        .andExpect(jsonPath("$.data.jobs.length()").value(2))
        .andExpect(jsonPath("$.data.jobs[1]").value("数据开发"))
        .andExpect(jsonPath("$.data.rows[0].values[0]").value(0.8))
        .andExpect(jsonPath("$.data.rows[0].values[1]").value(0.2))
        .andExpect(jsonPath("$.data.insights[0].type").value("最强技能组合"))
        .andExpect(jsonPath("$.data.insights[0].content").value(containsString("关联度 0.70")))
        .andExpect(jsonPath("$.data.combinations[0].combination").value("Java + Python"))
        .andExpect(jsonPath("$.data.combinations[0].association").value(0.7))
        .andExpect(jsonPath("$.data.combinations[0].jobCoveragePercent").value(35.0))
        .andExpect(jsonPath("$.data.combinations[0].level").value("核心能力"))
        .andExpect(jsonPath("$.data.combinations[0].suggestion").isNotEmpty())
        .andExpect(jsonPath("$.data.dataScopeLabel").value("去重有效职位数"));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(skillJobMatrixService).matrix(captor.capture());
    org.assertj.core.api.Assertions.assertThat(captor.getValue().region()).isEqualTo("江苏省");
    org.assertj.core.api.Assertions.assertThat(captor.getValue().industry()).isEqualTo("互联网");
  }

  @Test
  @DisplayName("周期取值非法：显式 400，不进入统计")
  void invalidPeriodReturns400() throws Exception {
    mockMvc.perform(get("/api/v1/analysis/skill-job-matrix")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q5"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("分析周期取值与类型不匹配")));
  }
}
