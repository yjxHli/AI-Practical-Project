package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.model.SkillRankingVO;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.TagFirstSeen;
import com.xjy.data.model.TagFrequencyCount;
import com.xjy.data.service.SkillHeatCalculator;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T166 技能热度排行口径测试（AC-96）。
 * 综合得分=需求频次+薪资溢价+需求增速三项加权（权重可配，满分 100）；"新晋"=本期首次出现且入榜。
 * Implements: spec.md#REQ-32、AC-96；plan.md#3.2 `/api/v1/dashboard/skill-ranking`。
 */
@DisplayName("SkillRankingService 技能热度排行（AC-96）")
class SkillRankingServiceTest {

  private SkillRankingMapper skillRankingMapper;

  @BeforeEach
  void setUp() {
    skillRankingMapper = mock(SkillRankingMapper.class);
  }

  @Test
  @DisplayName("AC-96 综合得分按三因子加权降序，TopN 截取，增长率与新晋标签正确")
  void ac96_scoresAreWeightedAndSortedWithTopNLimit() {
    stubRankingData();
    SkillRankingService service =
        new SkillRankingService(skillRankingMapper, new SkillHeatCalculator(0.4, 0.3, 0.3));

    SkillRankingVO result = service.ranking(filter(), 2);

    assertThat(result.topN()).isEqualTo(2);
    assertThat(result.totalTags()).isEqualTo(3);
    assertThat(result.items()).hasSize(2);

    SkillRankingVO.RankingItem first = result.items().get(0);
    assertThat(first.rank()).isEqualTo(1);
    assertThat(first.tagName()).isEqualTo("Java");
    assertThat(first.frequency()).isEqualTo(100);
    assertThat(first.heatScore()).isCloseTo(92.5, within(1e-9));
    assertThat(first.growthRatePercent()).isCloseTo(100.0, within(1e-9));
    assertThat(first.isNew()).isFalse();

    SkillRankingVO.RankingItem second = result.items().get(1);
    assertThat(second.rank()).isEqualTo(2);
    assertThat(second.tagName()).isEqualTo("Python");
    assertThat(second.heatScore()).isCloseTo(35.0, within(1e-9));
    assertThat(second.growthRatePercent()).isCloseTo(0.0, within(1e-9));
    assertThat(second.isNew()).isTrue();

    verify(skillRankingMapper).listTagStats(currentCriteria());
    verify(skillRankingMapper).listTagFrequency(previousCriteria());
    verify(skillRankingMapper).averageSalary(currentCriteria());
  }

  @Test
  @DisplayName("AC-96 权重可配置：变更权重后综合得分随之变化")
  void ac96_weightsAreConfigurable() {
    stubRankingData();
    SkillRankingService service =
        new SkillRankingService(skillRankingMapper, new SkillHeatCalculator(0.2, 0.3, 0.5));

    SkillRankingVO result = service.ranking(filter(), 3);

    SkillRankingVO.RankingItem python = result.items().stream()
        .filter(item -> item.tagName().equals("Python"))
        .findFirst().orElseThrow();
    assertThat(python.heatScore()).isCloseTo(25.0, within(1e-9));
  }

  @Test
  @DisplayName("AC-96 未指定 TopN 时默认取前 10，新晋仅为本期首次出现且入榜")
  void ac96_defaultTopNIsTenAndNewOnlyWhenFirstSeenInPeriodAndRanked() {
    stubRankingData();
    SkillRankingService service =
        new SkillRankingService(skillRankingMapper, new SkillHeatCalculator(0.4, 0.3, 0.3));

    SkillRankingVO result = service.ranking(filter(), null);

    assertThat(result.topN()).isEqualTo(10);
    assertThat(result.items()).hasSize(3);
    assertThat(result.items()).extracting(SkillRankingVO.RankingItem::tagName)
        .containsExactly("Java", "Python", "SQL");
    SkillRankingVO.RankingItem sql = result.items().get(2);
    assertThat(sql.isNew()).isTrue();
    assertThat(sql.growthRatePercent()).isCloseTo(100.0, within(1e-9));
  }

  @ParameterizedTest(name = "topN={0} 显式拒绝")
  @ValueSource(ints = {0, -1, 101})
  @DisplayName("AC-96 TopN 越界显式 400（PARAM_INVALID）")
  void ac96_invalidTopNIsRejected(int topN) {
    SkillRankingService service =
        new SkillRankingService(skillRankingMapper, new SkillHeatCalculator(0.4, 0.3, 0.3));

    assertThatThrownBy(() -> service.ranking(filter(), topN))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
  }

  /** 频次最高 100（Java）：得分=100×(0.4×1+0.3×0.75+0.3×1)=92.5；Python=35.0；SQL=34.0。 */
  private void stubRankingData() {
    when(skillRankingMapper.listTagStats(currentCriteria())).thenReturn(List.of(
        new SkillTagStat(1L, "Java", 100, 15000.0),
        new SkillTagStat(2L, "Python", 50, 10000.0),
        new SkillTagStat(3L, "SQL", 10, null)));
    when(skillRankingMapper.listTagFrequency(previousCriteria())).thenReturn(List.of(
        new TagFrequencyCount(1L, 50),
        new TagFrequencyCount(2L, 50)));
    when(skillRankingMapper.averageSalary(currentCriteria())).thenReturn(10000.0);
    when(skillRankingMapper.listFirstSeenDates(currentCriteria())).thenReturn(List.of(
        new TagFirstSeen(1L, LocalDate.of(2025, 1, 1)),
        new TagFirstSeen(2L, LocalDate.of(2026, 8, 1)),
        new TagFirstSeen(3L, LocalDate.of(2026, 7, 1))));
  }

  private static DashboardFilter filter() {
    return new DashboardFilter(DashboardFilter.PeriodType.QUARTER, "2026Q3",
        "江苏省", "互联网", "SOFTWARE_RD");
  }

  private static StatsCriteria currentCriteria() {
    return new StatsCriteria(Scope.LABELED_JOB, LocalDate.of(2026, 7, 1),
        LocalDate.of(2026, 9, 30), "江苏省", "互联网", "SOFTWARE_RD");
  }

  private static StatsCriteria previousCriteria() {
    return new StatsCriteria(Scope.LABELED_JOB, LocalDate.of(2025, 7, 1),
        LocalDate.of(2025, 9, 30), "江苏省", "互联网", "SOFTWARE_RD");
  }
}
