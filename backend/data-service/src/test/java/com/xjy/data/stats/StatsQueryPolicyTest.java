package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;

import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.data.stats.StatsQueryPolicy.StatsRow;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * T152 统计口径过滤表格驱动测试（五组合矩阵，对应 plan §5.2 ③）。
 * Implements: spec.md#INV-01、INV-02、INV-09、AC-20、AC-85；plan.md#2.4 StatsQueryPolicy、#5.2 ③。
 */
@DisplayName("StatsQueryPolicy 统计口径过滤（AC-20/AC-85）")
class StatsQueryPolicyTest {

  @ParameterizedTest(name = "AC-20/AC-85 五组合矩阵：{0}")
  @MethodSource("matrix")
  @DisplayName("AC-20 重复不进任何统计；AC-85 打标未完成计总量不计有效职位与 AI 协同占比")
  void matrixFollowsPolicy(
      String scenario,
      StatsRow row,
      boolean inTotal,
      boolean inEffective,
      boolean inAiCollab) {

    assertThat(StatsQueryPolicy.included(row, Scope.TOTAL))
        .as("岗位需求总量：%s", scenario)
        .isEqualTo(inTotal);
    assertThat(StatsQueryPolicy.included(row, Scope.EFFECTIVE_JOB))
        .as("有效职位/岗位族统计：%s", scenario)
        .isEqualTo(inEffective);
    assertThat(StatsQueryPolicy.included(row, Scope.AI_COLLAB))
        .as("AI 协同占比：%s", scenario)
        .isEqualTo(inAiCollab);
  }

  @Test
  @DisplayName("REQ-14 技能标签口径：打标完成即计入，不要求岗位族")
  void labeledScopeRequiresCompletedOnly() {
    assertThat(StatsQueryPolicy.included(
            row(false, false, null, "COMPLETED", false), Scope.LABELED_JOB))
        .as("打标完成但无岗位族：技能标签仍计入")
        .isTrue();
    assertThat(StatsQueryPolicy.included(
            row(false, false, "SOFTWARE_RD", "PENDING", false), Scope.LABELED_JOB))
        .as("打标未完成：不计入技能标签")
        .isFalse();
    assertThat(StatsQueryPolicy.included(
            row(false, true, "SOFTWARE_RD", "COMPLETED", false), Scope.LABELED_JOB))
        .as("重复标记：不计入技能标签")
        .isFalse();
    assertThat(StatsQueryPolicy.included(
            row(true, false, "SOFTWARE_RD", "COMPLETED", false), Scope.LABELED_JOB))
        .as("废弃记录：不计入技能标签")
        .isFalse();
  }

  static Stream<Arguments> matrix() {
    return Stream.of(
        Arguments.of("正常（去重+岗位族+已完成+协同）",
            row(false, false, "SOFTWARE_RD", "COMPLETED", true), true, true, true),
        Arguments.of("无岗位族（完成但未归类）",
            row(false, false, null, "COMPLETED", false), true, false, false),
        Arguments.of("打标进行中（PENDING）",
            row(false, false, "SOFTWARE_RD", "PENDING", false), true, false, false),
        Arguments.of("重复标记",
            row(false, true, "SOFTWARE_RD", "COMPLETED", true), false, false, false),
        Arguments.of("打标失败（FAILED）",
            row(false, false, null, "FAILED", false), true, false, false)
    );
  }

  private static StatsRow row(
      boolean discardFlag,
      boolean duplicateFlag,
      String jobFamily,
      String labelingStatus,
      boolean aiCollabFlag) {
    return new StatsRow(discardFlag, duplicateFlag, jobFamily, labelingStatus, aiCollabFlag);
  }
}
