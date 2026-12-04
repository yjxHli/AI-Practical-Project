package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.EnterpriseCoverageMapper;
import com.xjy.data.mapper.TargetCompanyMapper;
import com.xjy.data.model.EnterpriseCoverageVO;
import com.xjy.data.service.ImportFileParser;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T164 数据覆盖企业卡口径测试（AC-72）。
 * 去重企业主体数 + 本季度新增（首次入库）+ 覆盖城市数 + 目标企业覆盖率（清单已覆盖企业数÷清单总数）。
 * Implements: spec.md#REQ-31、AC-72；plan.md#1.2 GAP-03、#3.2。
 */
@DisplayName("EnterpriseCoverageService 数据覆盖企业卡（AC-72）")
class EnterpriseCoverageServiceTest {

  private EnterpriseCoverageMapper coverageMapper;
  private TargetCompanyMapper targetCompanyMapper;
  private EnterpriseCoverageService service;

  @BeforeEach
  void setUp() {
    coverageMapper = mock(EnterpriseCoverageMapper.class);
    targetCompanyMapper = mock(TargetCompanyMapper.class);
    service = new EnterpriseCoverageService(coverageMapper, targetCompanyMapper,
        new ImportFileParser(),
        Clock.fixed(Instant.parse("2026-11-29T08:00:00Z"), ZoneId.of("UTC")));
  }

  @Test
  @DisplayName("AC-72 覆盖率=清单中已有数据企业数÷清单总数，保留 1 位小数")
  void ac72_coverageMetricsUseTargetListAsDenominator() {
    when(coverageMapper.countDistinctCompanies(criteria())).thenReturn(120L);
    when(coverageMapper.countNewCompanies(criteria())).thenReturn(8L);
    when(coverageMapper.countDistinctCities(criteria())).thenReturn(9L);
    when(targetCompanyMapper.countAll()).thenReturn(25L);
    when(targetCompanyMapper.countMatchedCompanies()).thenReturn(23L);

    EnterpriseCoverageVO card = service.coverage(filter());

    assertThat(card.companyCount()).isEqualTo(120);
    assertThat(card.newCompanyCount()).isEqualTo(8);
    assertThat(card.cityCount()).isEqualTo(9);
    assertThat(card.targetCompanyTotal()).isEqualTo(25);
    assertThat(card.matchedTargetCompanyCount()).isEqualTo(23);
    assertThat(card.targetCoveragePercent()).isCloseTo(92.0, within(1e-9));
    assertThat(card.dataScopeLabel()).isEqualTo("去重企业主体数");
  }

  @Test
  @DisplayName("AC-72 目标清单缺失：覆盖率显式 null（基准缺失）")
  void ac72_missingTargetBaselineIsNotComputable() {
    when(coverageMapper.countDistinctCompanies(criteria())).thenReturn(120L);
    when(coverageMapper.countNewCompanies(criteria())).thenReturn(8L);
    when(coverageMapper.countDistinctCities(criteria())).thenReturn(9L);
    when(targetCompanyMapper.countAll()).thenReturn(0L);
    when(targetCompanyMapper.countMatchedCompanies()).thenReturn(0L);

    EnterpriseCoverageVO card = service.coverage(filter());

    assertThat(card.targetCompanyTotal()).isZero();
    assertThat(card.targetCoveragePercent()).isNull();
  }

  @Test
  @DisplayName("AC-72 覆盖率按 1 位小数四舍五入")
  void ac72_coverageIsRoundedToOneDecimal() {
    when(coverageMapper.countDistinctCompanies(criteria())).thenReturn(10L);
    when(coverageMapper.countNewCompanies(criteria())).thenReturn(1L);
    when(coverageMapper.countDistinctCities(criteria())).thenReturn(2L);
    when(targetCompanyMapper.countAll()).thenReturn(7L);
    when(targetCompanyMapper.countMatchedCompanies()).thenReturn(3L);

    EnterpriseCoverageVO card = service.coverage(filter());

    assertThat(card.targetCoveragePercent()).isCloseTo(42.9, within(1e-9));
  }

  private static DashboardFilter filter() {
    return new DashboardFilter(DashboardFilter.PeriodType.QUARTER, "2026Q3",
        "江苏省", "互联网", "SOFTWARE_RD");
  }

  private static StatsCriteria criteria() {
    return new StatsCriteria(Scope.TOTAL, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 9, 30),
        "江苏省", "互联网", "SOFTWARE_RD");
  }
}
