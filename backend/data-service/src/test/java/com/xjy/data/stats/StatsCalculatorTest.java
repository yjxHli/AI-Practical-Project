package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;

/**
 * T150 同比/环比计算表格驱动测试（纯函数，无 web/db 依赖）。
 * Implements: spec.md#INV-06、AC-15、AC-16、AC-17；plan.md#5.2 ②。
 */
@DisplayName("StatsCalculator 同比/环比（INV-06）")
class StatsCalculatorTest {

  @Nested
  @DisplayName("AC-15 季度口径：同比对比上年同季度、环比对比上一季度")
  class Quarterly {

    @ParameterizedTest(name = "AC-15 季度同比：{0}（{1} vs {2}）→ {3}%")
    @CsvSource(delimiter = '|', value = {
      "2026Q3 对比 2025Q3|1200|1000|20.0",
      "2026Q3 对比 2025Q3 下降|800|1000|-20.0"
    })
    @DisplayName("AC-15 季度同比 =(本期−上年同季度)/上年同季度×100%")
    void quarterlyYoy(String scenario, long current, long sameQuarterLastYear, double expected) {
      StatsCalculator.ChangeRate rate = StatsCalculator.yoy(current, sameQuarterLastYear);

      assertThat(rate.computable()).isTrue();
      assertThat(rate.percent()).isCloseTo(expected, within(1e-9));
    }

    @ParameterizedTest(name = "AC-15 季度环比：{0}（{1} vs {2}）→ {3}%")
    @CsvSource(delimiter = '|', value = {
      "2026Q3 对比 2026Q2|1200|960|25.0",
      "2026Q3 对比 2026Q2 下降|900|1000|-10.0"
    })
    @DisplayName("AC-15 季度环比 =(本期−上季度)/上季度×100%")
    void quarterlyPeriodOverPeriod(String scenario, long current, long previousQuarter, double expected) {
      StatsCalculator.ChangeRate rate = StatsCalculator.periodOverPeriod(current, previousQuarter);

      assertThat(rate.computable()).isTrue();
      assertThat(rate.percent()).isCloseTo(expected, within(1e-9));
    }
  }

  @Nested
  @DisplayName("AC-16 年度口径：同比对比上一年度、环比对比上一期")
  class Yearly {

    @ParameterizedTest(name = "AC-16 年度同比：{0}（{1} vs {2}）→ {3}%")
    @CsvSource(delimiter = '|', value = {
      "2026 年度对比 2025 年度|1200|1000|20.0",
      "2026 年度对比 2025 年度 下降|800|1000|-20.0"
    })
    @DisplayName("AC-16 年度同比 =(本年度−上一年度)/上一年度×100%")
    void yearlyYoy(String scenario, long current, long previousYear, double expected) {
      StatsCalculator.ChangeRate rate = StatsCalculator.yoy(current, previousYear);

      assertThat(rate.computable()).isTrue();
      assertThat(rate.percent()).isCloseTo(expected, within(1e-9));
    }

    @ParameterizedTest(name = "AC-16 年度环比：{0}（{1} vs {2}）→ {3}%")
    @CsvSource(delimiter = '|', value = {
      "2026 年度对比 2025 年度|800|640|25.0",
      "2026 年度对比 2025 年度 下降|600|800|-25.0"
    })
    @DisplayName("AC-16 年度环比 =(本年度−上一期)/上一期×100%")
    void yearlyPeriodOverPeriod(String scenario, long current, long previousYear, double expected) {
      StatsCalculator.ChangeRate rate = StatsCalculator.periodOverPeriod(current, previousYear);

      assertThat(rate.computable()).isTrue();
      assertThat(rate.percent()).isCloseTo(expected, within(1e-9));
    }
  }

  @Nested
  @DisplayName("AC-17 同期/上期无数据：显式“无法计算”，不显示 0%")
  class NotComputable {

    @ParameterizedTest(name = "AC-17 同期/上期为 0（无数据）→ 无法计算：{0}")
    @MethodSource("zeroBase")
    @DisplayName("AC-17 同期/上期为 0 时同比与环比均不可计算且不返回 0%")
    void zeroBaseNotComputable(Long base) {
      assertNotComputable(StatsCalculator.yoy(500, base));
      assertNotComputable(StatsCalculator.periodOverPeriod(500, base));
    }

    static Stream<Arguments> zeroBase() {
      return Stream.of(Arguments.of(0L));
    }

    @ParameterizedTest(name = "AC-17 同期/上期无数据（null）→ 无法计算")
    @NullSource
    @DisplayName("AC-17 同期/上期无数据（null）时同比与环比均不可计算且不返回 0%")
    void nullBaseNotComputable(Long base) {
      assertNotComputable(StatsCalculator.yoy(500, base));
      assertNotComputable(StatsCalculator.periodOverPeriod(500, base));
    }

    private void assertNotComputable(StatsCalculator.ChangeRate rate) {
      assertThat(rate.computable()).isFalse();
      assertThat(rate.percent()).isNull();
    }
  }

  @Nested
  @DisplayName("INV-06 本期与基数相等：0.0% 可计算（区别于无数据的禁止 0%）")
  class ZeroGrowth {

    @Test
    @DisplayName("INV-06 本期与基数相等 → 0.0% 可计算")
    void zeroGrowthIsComputable() {
      StatsCalculator.ChangeRate rate = StatsCalculator.yoy(1000, 1000L);

      assertThat(rate.computable()).isTrue();
      assertThat(rate.percent()).isEqualTo(0.0);
    }
  }
}
