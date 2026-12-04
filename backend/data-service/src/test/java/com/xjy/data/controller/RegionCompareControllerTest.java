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

import com.xjy.data.model.RegionCompareVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.RegionCompareService;
import com.xjy.web.GlobalExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * T168 区域岗位需求对比 API 契约测试（AC-97）：筛选与本地城市参数解析、VO 字段。
 * TOP6/本地/极差口径由 RegionCompareServiceTest 覆盖；本测试只验证控制器装配与响应字段。
 * Implements: spec.md#REQ-33、AC-97；plan.md#3.2 `/api/v1/dashboard/region-comparison`。
 */
@DisplayName("区域岗位需求对比 API（REQ-33/AC-97）")
class RegionCompareControllerTest {

  private RegionCompareService regionCompareService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    regionCompareService = mock(RegionCompareService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(new RegionCompareController(regionCompareService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-97 返回 TOP6 横向条形数据、【本地】标记、极差倍数与需求核心城市")
  void ac97_returnsRegionComparisonContract() throws Exception {
    when(regionCompareService.compare(any(), eq("南京"))).thenReturn(new RegionCompareVO(
        List.of(
            new RegionCompareVO.CityDemand("上海", 100, false),
            new RegionCompareVO.CityDemand("南京", 40, true)),
        2.5,
        "上海",
        "去重有效职位数"));

    mockMvc.perform(get("/api/v1/dashboard/region-comparison")
            .param("periodType", "QUARTER")
            .param("periodValue", "2026Q3")
            .param("region", "江苏省")
            .param("city", "南京"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.cities.length()").value(2))
        .andExpect(jsonPath("$.data.cities[0].city").value("上海"))
        .andExpect(jsonPath("$.data.cities[0].jobCount").value(100))
        .andExpect(jsonPath("$.data.cities[0].local").value(false))
        .andExpect(jsonPath("$.data.cities[1].city").value("南京"))
        .andExpect(jsonPath("$.data.cities[1].local").value(true))
        .andExpect(jsonPath("$.data.maxMinRatio").value(2.5))
        .andExpect(jsonPath("$.data.coreCity").value("上海"));

    ArgumentCaptor<DashboardFilter> captor = ArgumentCaptor.forClass(DashboardFilter.class);
    verify(regionCompareService).compare(captor.capture(), eq("南京"));
    DashboardFilter filter = captor.getValue();
    assertThat(filter.periodType()).isEqualTo(PeriodType.QUARTER);
    assertThat(filter.periodValue()).isEqualTo("2026Q3");
    assertThat(filter.region()).isEqualTo("江苏省");
  }

  @Test
  @DisplayName("REQ-12 非法周期参数：显式 400（PARAM_INVALID）")
  void invalidPeriodIsRejected() throws Exception {
    mockMvc.perform(get("/api/v1/dashboard/region-comparison")
            .param("periodType", "YEAR")
            .param("periodValue", "2026Q3"))
        .andExpect(status().isBadRequest());
  }
}
