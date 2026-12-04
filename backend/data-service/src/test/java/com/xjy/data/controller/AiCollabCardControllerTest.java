package com.xjy.data.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.data.model.AiCollabVO;
import com.xjy.data.stats.AiCollabService;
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
 * T164 AI 协同岗位结构卡 API 契约测试（AC-72）：总占比、固定 2 子类图例、同比 PP 的 HTTP 契约。
 * 占比与 PP 口径由 AiCollabServiceTest 覆盖；本测试只验证控制器装配与响应字段。
 * Implements: spec.md#REQ-30、AC-72；plan.md#3.2 `/api/v1/dashboard/ai-collab`。
 */
@DisplayName("AI 协同岗位结构卡 API（REQ-30/AC-72）")
class AiCollabCardControllerTest {

  private AiCollabService aiCollabService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    aiCollabService = mock(AiCollabService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(new AiCollabController(aiCollabService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-72 环形图中心=总占比，固定 2 子类图例之和=总占比，同比提升=PP")
  void ac72_returnsStructureWithTwoSubtypesAndPp() throws Exception {
    when(aiCollabService.aiCollab(any())).thenReturn(new AiCollabVO(
        30.0,
        List.of(
            new AiCollabVO.SubtypeRatio("AI_APP_DEV", "AI 应用开发", 20.0),
            new AiCollabVO.SubtypeRatio("AI_TEST_OPS", "AI 辅助测试·运维", 10.0)),
        new AiCollabVO.PpChange(true, 5.0),
        "去重有效职位数", false));

    mockMvc.perform(get("/api/v1/dashboard/ai-collab")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q3")
            .param("region", "江苏省")
            .param("industry", "互联网")
            .param("jobFamily", "SOFTWARE_RD"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalRatioPercent").value(30.0))
        .andExpect(jsonPath("$.data.subtypes.length()").value(2))
        .andExpect(jsonPath("$.data.subtypes[0].aiCollabType").value("AI_APP_DEV"))
        .andExpect(jsonPath("$.data.subtypes[0].label").value("AI 应用开发"))
        .andExpect(jsonPath("$.data.subtypes[0].ratioPercent").value(20.0))
        .andExpect(jsonPath("$.data.subtypes[1].aiCollabType").value("AI_TEST_OPS"))
        .andExpect(jsonPath("$.data.subtypes[1].label").value("AI 辅助测试·运维"))
        .andExpect(jsonPath("$.data.subtypes[1].ratioPercent").value(10.0))
        .andExpect(jsonPath("$.data.yoyPp.computable").value(true))
        .andExpect(jsonPath("$.data.yoyPp.pp").value(5.0));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(aiCollabService).aiCollab(captor.capture());
    DashboardFilter filter = captor.getValue();
    assertThat(filter.periodType()).isEqualTo(PeriodType.QUARTER);
    assertThat(filter.periodValue()).isEqualTo("2026Q3");
    assertThat(filter.region()).isEqualTo("江苏省");
    assertThat(filter.jobFamily()).isEqualTo("SOFTWARE_RD");
  }

  @Test
  @DisplayName("AC-72 上年同期无软件相关岗位：同比 PP 显式不可计算")
  void ac72_previousPeriodMissingIsNotComputable() throws Exception {
    when(aiCollabService.aiCollab(any())).thenReturn(new AiCollabVO(
        30.0,
        List.of(
            new AiCollabVO.SubtypeRatio("AI_APP_DEV", "AI 应用开发", 20.0),
            new AiCollabVO.SubtypeRatio("AI_TEST_OPS", "AI 辅助测试·运维", 10.0)),
        new AiCollabVO.PpChange(false, null),
        "去重有效职位数", false));

    mockMvc.perform(get("/api/v1/dashboard/ai-collab")
            .param("periodType", "YEAR")
            .param("periodValue", "2026"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.totalRatioPercent").value(30.0))
        .andExpect(jsonPath("$.data.yoyPp.computable").value(false))
        .andExpect(jsonPath("$.data.yoyPp.pp").value(nullValue()));
  }

  @Test
  @DisplayName("REQ-12 非法周期参数：显式 400（PARAM_INVALID）")
  void invalidPeriodIsRejected() throws Exception {
    mockMvc.perform(get("/api/v1/dashboard/ai-collab")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026"))
        .andExpect(status().isBadRequest());
  }
}
