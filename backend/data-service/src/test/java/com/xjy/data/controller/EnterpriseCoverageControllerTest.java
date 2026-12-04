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

import com.xjy.data.model.EnterpriseCoverageVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.EnterpriseCoverageService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * T164 数据覆盖企业卡 API 契约测试（AC-72）：去重企业/新增/城市/目标企业覆盖率的 HTTP 契约。
 * 覆盖口径由 EnterpriseCoverageServiceTest 覆盖；本测试只验证控制器装配与响应字段。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2 `/api/v1/dashboard/enterprise-coverage`。
 */
@DisplayName("数据覆盖企业卡 API（REQ-31/AC-72）")
class EnterpriseCoverageControllerTest {

  private EnterpriseCoverageService enterpriseCoverageService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    enterpriseCoverageService = mock(EnterpriseCoverageService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(
            new EnterpriseCoverageController(enterpriseCoverageService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-72 返回去重企业数、本季度新增、覆盖城市数与目标企业覆盖率")
  void ac72_returnsCoverageMetrics() throws Exception {
    when(enterpriseCoverageService.coverage(any()))
        .thenReturn(new EnterpriseCoverageVO(120, 8, 9, 25, 23, 92.0, "去重企业主体数"));

    mockMvc.perform(get("/api/v1/dashboard/enterprise-coverage")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q3")
            .param("region", "江苏省")
            .param("industry", "互联网")
            .param("jobFamily", "SOFTWARE_RD"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.companyCount").value(120))
        .andExpect(jsonPath("$.data.newCompanyCount").value(8))
        .andExpect(jsonPath("$.data.cityCount").value(9))
        .andExpect(jsonPath("$.data.targetCompanyTotal").value(25))
        .andExpect(jsonPath("$.data.matchedTargetCompanyCount").value(23))
        .andExpect(jsonPath("$.data.targetCoveragePercent").value(92.0));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(enterpriseCoverageService).coverage(captor.capture());
    DashboardFilter filter = captor.getValue();
    assertThat(filter.periodType()).isEqualTo(PeriodType.QUARTER);
    assertThat(filter.periodValue()).isEqualTo("2026Q3");
    assertThat(filter.region()).isEqualTo("江苏省");
  }

  @Test
  @DisplayName("AC-72 目标清单缺失：覆盖率显式 null（基准缺失），不展示 0%")
  void ac72_missingTargetBaselineIsNull() throws Exception {
    when(enterpriseCoverageService.coverage(any()))
        .thenReturn(new EnterpriseCoverageVO(120, 8, 9, 0, 0, null, "去重企业主体数"));

    mockMvc.perform(get("/api/v1/dashboard/enterprise-coverage")
            .param("periodType", "YEAR")
            .param("periodValue", "2026"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.targetCompanyTotal").value(0))
        .andExpect(jsonPath("$.data.targetCoveragePercent").value(nullValue()));
  }

  @Test
  @DisplayName("REQ-12 非法周期参数：显式 400（PARAM_INVALID）")
  void invalidPeriodIsRejected() throws Exception {
    mockMvc.perform(get("/api/v1/dashboard/enterprise-coverage")
            .param("periodType", "YEAR")
            .param("periodValue", "2026Q3"))
        .andExpect(status().isBadRequest());
  }
}
