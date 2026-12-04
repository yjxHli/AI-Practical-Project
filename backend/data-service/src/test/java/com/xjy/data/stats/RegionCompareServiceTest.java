package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.RegionCompareMapper;
import com.xjy.data.model.CityJobCount;
import com.xjy.data.model.RegionCompareVO;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T168 区域岗位需求对比口径测试（AC-97）。
 * 岗位数 TOP6 城市动态取前；当前账号城市在榜时【本地】高亮，不在榜不返回；
 * 极差倍数=最大值÷最小值，需求核心=岗位数最多城市（动态生成）。
 * Implements: spec.md#REQ-33、AC-97；plan.md#3.2 `/api/v1/dashboard/region-comparison`。
 */
@DisplayName("RegionCompareService 区域岗位需求对比（AC-97）")
class RegionCompareServiceTest {

  private RegionCompareMapper regionCompareMapper;
  private RegionCompareService service;

  @BeforeEach
  void setUp() {
    regionCompareMapper = mock(RegionCompareMapper.class);
    service = new RegionCompareService(regionCompareMapper);
  }

  @Test
  @DisplayName("AC-97 岗位数 TOP6 动态取前；本地城市在榜高亮；极差倍数=最大值÷最小值")
  void ac97_topSixDynamicWithLocalTagAndExtremumRatio() {
    when(regionCompareMapper.listCityJobCounts(criteria())).thenReturn(List.of(
        new CityJobCount("上海", 100),
        new CityJobCount("苏州", 80),
        new CityJobCount("杭州", 60),
        new CityJobCount("南京", 40),
        new CityJobCount("无锡", 20),
        new CityJobCount("合肥", 10),
        new CityJobCount("宁波", 5),
        new CityJobCount("常州", 2)));

    RegionCompareVO result = service.compare(filter(), "南京");

    assertThat(result.cities()).hasSize(6);
    assertThat(result.cities()).extracting(RegionCompareVO.CityDemand::city)
        .containsExactly("上海", "苏州", "杭州", "南京", "无锡", "合肥");
    assertThat(result.cities().get(0).jobCount()).isEqualTo(100);
    assertThat(result.cities()).filteredOn(RegionCompareVO.CityDemand::local)
        .extracting(RegionCompareVO.CityDemand::city).containsExactly("南京");
    assertThat(result.maxMinRatio()).isCloseTo(10.0, within(1e-9));
    assertThat(result.coreCity()).isEqualTo("上海");
  }

  @Test
  @DisplayName("AC-97 当前账号城市不在 TOP6：不返回【本地】标记")
  void ac97_localCityOutsideTopSixIsNotMarked() {
    when(regionCompareMapper.listCityJobCounts(criteria())).thenReturn(List.of(
        new CityJobCount("上海", 100),
        new CityJobCount("苏州", 80),
        new CityJobCount("杭州", 60),
        new CityJobCount("南京", 40),
        new CityJobCount("无锡", 20),
        new CityJobCount("合肥", 10),
        new CityJobCount("宁波", 5)));

    RegionCompareVO result = service.compare(filter(), "宁波");

    assertThat(result.cities()).noneMatch(RegionCompareVO.CityDemand::local);
  }

  @Test
  @DisplayName("AC-97 上榜城市不足 2 个或最小值为 0：极差倍数不可计算（null）")
  void ac97_extremumRatioBoundaryIsNull() {
    when(regionCompareMapper.listCityJobCounts(criteria())).thenReturn(List.of(
        new CityJobCount("上海", 100),
        new CityJobCount("苏州", 0)));

    RegionCompareVO zeroMin = service.compare(filter(), null);
    assertThat(zeroMin.maxMinRatio()).isNull();
    assertThat(zeroMin.coreCity()).isEqualTo("上海");

    when(regionCompareMapper.listCityJobCounts(criteria()))
        .thenReturn(List.of(new CityJobCount("上海", 100)));
    RegionCompareVO single = service.compare(filter(), null);
    assertThat(single.cities()).hasSize(1);
    assertThat(single.maxMinRatio()).isNull();
  }

  private static DashboardFilter filter() {
    return new DashboardFilter(DashboardFilter.PeriodType.QUARTER, "2026Q3",
        "江苏省", "互联网", "SOFTWARE_RD");
  }

  private static StatsCriteria criteria() {
    return new StatsCriteria(Scope.EFFECTIVE_JOB, LocalDate.of(2026, 7, 1),
        LocalDate.of(2026, 9, 30), "江苏省", "互联网", "SOFTWARE_RD");
  }
}
