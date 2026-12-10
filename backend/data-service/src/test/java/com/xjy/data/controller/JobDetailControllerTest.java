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

import com.xjy.data.model.JobDetailVO;
import com.xjy.data.model.PageVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.JobDetailService;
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
 * T170 岗位需求明细 API 契约测试（AC-37）：筛选与分页参数解析、VO 字段。
 * 排序/同比/技能口径由 JobDetailServiceTest 覆盖；本测试只验证控制器装配与响应字段。
 * Implements: spec.md#REQ-35、AC-37；plan.md#3.2 `/api/v1/dashboard/job-details`。
 */
@DisplayName("岗位需求明细 API（REQ-35/AC-37）")
class JobDetailControllerTest {

  private JobDetailService jobDetailService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    jobDetailService = mock(JobDetailService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(new JobDetailController(jobDetailService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-37 返回岗位名称、岗位族、需求量、同比、核心技能、紧缺指数与状态")
  void ac37_returnsJobDetailContract() throws Exception {
    when(jobDetailService.jobDetails(any(), eq(2), eq(10))).thenReturn(new PageVO<>(
        List.of(
            new JobDetailVO("Java开发", "软件研发", 100L,
                StatsCalculator.yoy(100, 80L), List.of("Java", "Spring"), 82.5, "紧缺"),
            new JobDetailVO("测试工程师", "测试运维", 40L,
                StatsCalculator.yoy(40, null), List.of("Selenium"), 55.0, "平稳")),
        12L));

    mockMvc.perform(get("/api/v1/dashboard/job-details")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q3")
            .param("region", "江苏省")
            .param("page", "2")
            .param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(12))
        .andExpect(jsonPath("$.data.records.length()").value(2))
        .andExpect(jsonPath("$.data.records[0].jobName").value("Java开发"))
        .andExpect(jsonPath("$.data.records[0].jobFamily").value("软件研发"))
        .andExpect(jsonPath("$.data.records[0].demandCount").value(100))
        .andExpect(jsonPath("$.data.records[0].yoy.computable").value(true))
        .andExpect(jsonPath("$.data.records[0].yoy.percent").value(25.0))
        .andExpect(jsonPath("$.data.records[0].coreSkills.length()").value(2))
        .andExpect(jsonPath("$.data.records[0].shortageIndex").value(82.5))
        .andExpect(jsonPath("$.data.records[0].shortageStatus").value("紧缺"))
        .andExpect(jsonPath("$.data.records[1].yoy.computable").value(false));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(jobDetailService).jobDetails(captor.capture(), eq(2), eq(10));
    DashboardFilter filter = captor.getValue();
    assertThat(filter.periodType()).isEqualTo(PeriodType.QUARTER);
    assertThat(filter.periodValue()).isEqualTo("2026Q3");
    assertThat(filter.region()).isEqualTo("江苏省");
  }
}
