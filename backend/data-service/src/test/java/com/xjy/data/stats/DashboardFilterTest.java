package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T154 统一筛选契约测试：DashboardFilter 绑定、周期切换与参数校验。
 * Implements: spec.md#REQ-12、AC-14、AC-34；plan.md#3.2 DashboardFilter（C-04：企业为查询条件非筛选维度）。
 */
@DisplayName("DashboardFilter 统一筛选契约（REQ-12/AC-14/AC-34）")
class DashboardFilterTest {

  @Test
  @DisplayName("AC-14 年度 + 省 + 行业 + 岗位族组合完整绑定")
  void yearlyCombinationBindsAllDimensions() {
    DashboardFilter filter = new DashboardFilter(
        PeriodType.YEAR, "2026", "江苏省", "软件和信息技术服务业", "SOFTWARE_RD");

    assertThat(filter.periodType()).isEqualTo(PeriodType.YEAR);
    assertThat(filter.periodValue()).isEqualTo("2026");
    assertThat(filter.region()).isEqualTo("江苏省");
    assertThat(filter.industry()).isEqualTo("软件和信息技术服务业");
    assertThat(filter.jobFamily()).isEqualTo("SOFTWARE_RD");
    assertThat(filter.periodStart()).isEqualTo(LocalDate.of(2026, 1, 1));
    assertThat(filter.periodEnd()).isEqualTo(LocalDate.of(2026, 12, 31));
  }

  @Test
  @DisplayName("AC-14 季度组合解析为季度起止日期（按招聘需求发布时间归属）")
  void quarterlyCombinationResolvesQuarterRange() {
    DashboardFilter filter = new DashboardFilter(
        PeriodType.QUARTER, "2026Q3", "杭州市", "互联网", "DATA_AI");

    assertThat(filter.region()).isEqualTo("杭州市");
    assertThat(filter.periodStart()).isEqualTo(LocalDate.of(2026, 7, 1));
    assertThat(filter.periodEnd()).isEqualTo(LocalDate.of(2026, 9, 30));
  }

  @Test
  @DisplayName("AC-34 周期切换：同一筛选组合下年度与季度解析出不同时间范围")
  void periodSwitchChangesResolvedRange() {
    DashboardFilter yearly = new DashboardFilter(
        PeriodType.YEAR, "2026", "长三角", "互联网", "TEST_OPS");
    DashboardFilter quarterly = new DashboardFilter(
        PeriodType.QUARTER, "2026Q3", "长三角", "互联网", "TEST_OPS");

    assertThat(yearly.periodStart()).isNotEqualTo(quarterly.periodStart());
    assertThat(yearly.periodEnd()).isNotEqualTo(quarterly.periodEnd());
    assertThat(yearly).isNotEqualTo(quarterly);
  }

  @Test
  @DisplayName("REQ-39 近四个季度：以结束季度为终点向前覆盖 4 个连续季度")
  void recentFourQuartersCoversFourConsecutiveQuarters() {
    DashboardFilter filter = new DashboardFilter(
        PeriodType.RECENT_4_QUARTERS, "2026Q3", null, null, null);

    assertThat(filter.rollingFourQuarters()).isTrue();
    assertThat(filter.periodStart()).isEqualTo(LocalDate.of(2025, 10, 1));
    assertThat(filter.periodEnd()).isEqualTo(LocalDate.of(2026, 9, 30));
  }

  @Test
  @DisplayName("REQ-39 近四个季度：跨年结束季度（Q1）同样回溯 3 个季度")
  void recentFourQuartersCrossesYearBoundary() {
    DashboardFilter filter = new DashboardFilter(
        PeriodType.RECENT_4_QUARTERS, "2026Q1", null, null, null);

    assertThat(filter.periodStart()).isEqualTo(LocalDate.of(2025, 4, 1));
    assertThat(filter.periodEnd()).isEqualTo(LocalDate.of(2026, 3, 31));
  }

  @Test
  @DisplayName("REQ-12 区域缺省=长三角全域；空白行业/岗位族=全部")
  void blankOptionalDimensionsMeanAll() {
    DashboardFilter filter = new DashboardFilter(PeriodType.YEAR, "2026", " ", "  ", null);

    assertThat(filter.allYangtzeDelta()).isTrue();
    assertThat(filter.region()).isNull();
    assertThat(filter.industry()).isNull();
    assertThat(filter.jobFamily()).isNull();
  }

  @Test
  @DisplayName("REQ-12 指定省/市时不再视为长三角全域")
  void specifiedRegionIsNotAllYangtzeDelta() {
    DashboardFilter filter = new DashboardFilter(
        PeriodType.YEAR, "2026", "浙江省", null, null);

    assertThat(filter.allYangtzeDelta()).isFalse();
  }

  @Test
  @DisplayName("REQ-12 周期类型为空时显式拒绝（参数非法）")
  void missingPeriodTypeIsRejected() {
    assertThatThrownBy(() -> new DashboardFilter(null, "2026", null, null, null))
        .isInstanceOf(ApiException.class)
        .extracting(error -> ((ApiException) error).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
  }

  @ParameterizedTest(name = "REQ-12 周期与取值不匹配：periodType={0}, periodValue={1}")
  @CsvSource({
    "QUARTER, 2026",
    "QUARTER, 2026Q5",
    "QUARTER, -2026Q1",
    "YEAR, 2026Q3",
    "YEAR, 26",
    "RECENT_4_QUARTERS, 2026",
    "RECENT_4_QUARTERS, 2026Q5"
  })
  @DisplayName("REQ-12 周期取值与周期类型不匹配时显式拒绝")
  void mismatchedPeriodValueIsRejected(PeriodType type, String value) {
    assertThatThrownBy(() -> new DashboardFilter(type, value, null, null, null))
        .isInstanceOf(ApiException.class)
        .extracting(error -> ((ApiException) error).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
  }

  @ParameterizedTest(name = "REQ-12 周期取值为空：{0}")
  @NullAndEmptySource
  @ValueSource(strings = {"  "})
  @DisplayName("REQ-12 周期取值为空时显式拒绝")
  void blankPeriodValueIsRejected(String value) {
    assertThatThrownBy(() -> new DashboardFilter(PeriodType.YEAR, value, null, null, null))
        .isInstanceOf(ApiException.class)
        .extracting(error -> ((ApiException) error).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
  }

  @ParameterizedTest(name = "REQ-12 非法岗位族：{0}")
  @ValueSource(strings = {"UNKNOWN", "软件研发", "SOFTWARE"})
  @DisplayName("REQ-12 岗位族仅接受固定三类编码")
  void invalidJobFamilyIsRejected(String jobFamily) {
    assertThatThrownBy(() ->
        new DashboardFilter(PeriodType.YEAR, "2026", null, null, jobFamily))
        .isInstanceOf(ApiException.class)
        .extracting(error -> ((ApiException) error).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
  }
}
