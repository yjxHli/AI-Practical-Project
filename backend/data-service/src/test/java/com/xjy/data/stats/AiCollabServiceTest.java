package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.AiCollabMapper;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.model.AiCollabTypeCount;
import com.xjy.data.model.AiCollabVO;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T164 AI 协同岗位结构卡口径测试（AC-72）。
 * 占比=协同岗位数÷当期软件相关岗位数（三个岗位族全部有效职位）；子类之和=总占比；同比提升=PP。
 * Implements: spec.md#REQ-30、AC-72、INV-04；plan.md#1.2 GAP-03、#3.2。
 */
@DisplayName("AiCollabService AI 协同岗位结构（AC-72）")
class AiCollabServiceTest {

  private StatsMapper statsMapper;
  private AiCollabMapper aiCollabMapper;
  private AiCollabService aiCollabService;

  @BeforeEach
  void setUp() {
    statsMapper = mock(StatsMapper.class);
    aiCollabMapper = mock(AiCollabMapper.class);
    aiCollabService = new AiCollabService(statsMapper, aiCollabMapper);
  }

  @Test
  @DisplayName("AC-72 占比分母=三个岗位族全部有效职位；固定 2 子类之和=总占比；同比提升=PP")
  void ac72_ratiosUseSoftwareJobsAsDenominatorAndSubtypesSumToTotal() {
    LocalDate start = LocalDate.of(2026, 7, 1);
    LocalDate end = LocalDate.of(2026, 9, 30);
    LocalDate previousStart = start.minusYears(1);
    LocalDate previousEnd = end.minusYears(1);
    when(statsMapper.countJobs(effective(start, end))).thenReturn(200L);
    when(statsMapper.countJobs(effective(previousStart, previousEnd))).thenReturn(160L);
    when(aiCollabMapper.countByCollabType(aiCollab(start, end)))
        .thenReturn(List.of(new AiCollabTypeCount("AI_APP_DEV", 40),
            new AiCollabTypeCount("AI_TEST_OPS", 20)));
    when(aiCollabMapper.countByCollabType(aiCollab(previousStart, previousEnd)))
        .thenReturn(List.of(new AiCollabTypeCount("AI_APP_DEV", 24),
            new AiCollabTypeCount("AI_TEST_OPS", 16)));

    AiCollabVO card = aiCollabService.aiCollab(filter());

    assertThat(card.totalRatioPercent()).isCloseTo(30.0, within(1e-9));
    assertThat(card.subtypes()).hasSize(2);
    assertThat(card.subtypes().get(0).aiCollabType()).isEqualTo("AI_APP_DEV");
    assertThat(card.subtypes().get(0).label()).isEqualTo("AI 应用开发");
    assertThat(card.subtypes().get(0).ratioPercent()).isCloseTo(20.0, within(1e-9));
    assertThat(card.subtypes().get(1).aiCollabType()).isEqualTo("AI_TEST_OPS");
    assertThat(card.subtypes().get(1).label()).isEqualTo("AI 辅助测试·运维");
    assertThat(card.subtypes().get(1).ratioPercent()).isCloseTo(10.0, within(1e-9));
    assertThat(card.subtypes().get(0).ratioPercent() + card.subtypes().get(1).ratioPercent())
        .isCloseTo(card.totalRatioPercent(), within(1e-9));
    assertThat(card.yoyPp().computable()).isTrue();
    assertThat(card.yoyPp().pp()).isCloseTo(5.0, within(1e-9));

    verify(statsMapper).countJobs(effective(previousStart, previousEnd));
    verify(aiCollabMapper).countByCollabType(aiCollab(previousStart, previousEnd));
  }

  @Test
  @DisplayName("AC-72 占比保留 1 位小数，子类之和与总占比完全一致")
  void ac72_ratiosAreRoundedToOneDecimalWithoutBreakingSubtypeSum() {
    LocalDate start = LocalDate.of(2026, 1, 1);
    LocalDate end = LocalDate.of(2026, 3, 31);
    when(statsMapper.countJobs(effective(start, end))).thenReturn(3L);
    when(statsMapper.countJobs(effective(start.minusYears(1), end.minusYears(1)))).thenReturn(0L);
    when(aiCollabMapper.countByCollabType(aiCollab(start, end)))
        .thenReturn(List.of(new AiCollabTypeCount("AI_APP_DEV", 1)));
    when(aiCollabMapper.countByCollabType(aiCollab(start.minusYears(1), end.minusYears(1))))
        .thenReturn(List.of());

    AiCollabVO card = aiCollabService.aiCollab(filter("2026Q1"));

    assertThat(card.totalRatioPercent()).isCloseTo(33.3, within(1e-9));
    assertThat(card.subtypes().get(0).ratioPercent()).isCloseTo(33.3, within(1e-9));
    assertThat(card.subtypes().get(1).ratioPercent()).isCloseTo(0.0, within(1e-9));
    assertThat(card.yoyPp().computable()).isFalse();
    assertThat(card.yoyPp().pp()).isNull();
  }

  @Test
  @DisplayName("AC-72 当期无软件相关岗位：占比不可计算（null），不以 0% 冒充")
  void ac72_zeroDenominatorIsNotComputable() {
    when(statsMapper.countJobs(effective(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 9, 30))))
        .thenReturn(0L);
    when(statsMapper.countJobs(effective(LocalDate.of(2025, 7, 1), LocalDate.of(2025, 9, 30))))
        .thenReturn(0L);
    when(aiCollabMapper.countByCollabType(
        aiCollab(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 9, 30)))).thenReturn(List.of());
    when(aiCollabMapper.countByCollabType(
        aiCollab(LocalDate.of(2025, 7, 1), LocalDate.of(2025, 9, 30)))).thenReturn(List.of());

    AiCollabVO card = aiCollabService.aiCollab(filter());

    assertThat(card.totalRatioPercent()).isNull();
    assertThat(card.subtypes()).hasSize(2);
    assertThat(card.subtypes().get(0).ratioPercent()).isNull();
    assertThat(card.subtypes().get(1).ratioPercent()).isNull();
    assertThat(card.yoyPp().computable()).isFalse();
    assertThat(card.yoyPp().pp()).isNull();
  }

  private static DashboardFilter filter() {
    return filter("2026Q3");
  }

  private static DashboardFilter filter(String periodValue) {
    return new DashboardFilter(DashboardFilter.PeriodType.QUARTER, periodValue,
        "江苏省", "互联网", "SOFTWARE_RD");
  }

  private static StatsCriteria effective(LocalDate start, LocalDate end) {
    return new StatsCriteria(Scope.EFFECTIVE_JOB, start, end, "江苏省", "互联网", "SOFTWARE_RD");
  }

  private static StatsCriteria aiCollab(LocalDate start, LocalDate end) {
    return new StatsCriteria(Scope.AI_COLLAB, start, end, "江苏省", "互联网", "SOFTWARE_RD");
  }
}
