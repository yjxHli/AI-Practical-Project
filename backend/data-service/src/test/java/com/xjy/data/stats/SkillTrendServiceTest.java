package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.xjy.data.client.CourseClient;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.mapper.SkillTrendMapper;
import com.xjy.data.model.CourseUpdatePromptVO;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.SkillTrendVO;
import com.xjy.data.model.TagFrequencyCount;
import com.xjy.data.model.TagJobNameCount;
import com.xjy.data.service.SkillHeatCalculator;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T225 技能热度趋势口径测试（AC-43）：核心技能季度折线、升降统计、明细与课程覆盖率/更新提示。
 * 热度指数复用 {@link SkillHeatCalculator}（C-09/ASM-10 同口径）；课程侧不可用显式 503（UH-17）。
 * Implements: spec.md#REQ-42、AC-43；plan.md#3.2 `/api/v1/analysis/skill-trend`（v3.36.0）。
 */
@DisplayName("SkillTrendService 技能热度趋势（AC-43）")
class SkillTrendServiceTest {

  private SkillRankingMapper skillRankingMapper;
  private SkillTrendMapper skillTrendMapper;
  private CourseClient courseClient;
  private SkillTrendService service;

  @BeforeEach
  void setUp() {
    skillRankingMapper = mock(SkillRankingMapper.class);
    skillTrendMapper = mock(SkillTrendMapper.class);
    courseClient = mock(CourseClient.class);
    service = new SkillTrendService(skillRankingMapper, skillTrendMapper, courseClient,
        new SkillHeatCalculator(0.4, 0.3, 0.3));
  }

  @Test
  @DisplayName("AC-43 核心技能取全周期热度 Top5，按所选年 4 个季度输出热度折线（无数据为 null）")
  void ac43_seriesTopSkillsQuarterlyHeat() {
    stubHappyPath();

    SkillTrendVO vo = service.skillTrend(filter());

    assertThat(vo.series()).hasSize(3);
    SkillTrendVO.SkillSeries java = vo.series().get(0);
    assertThat(java.tagId()).isEqualTo(1L);
    assertThat(java.tagName()).isEqualTo("Java");
    assertThat(java.points()).extracting(SkillTrendVO.QuarterPoint::label)
        .containsExactly("2026Q1", "2026Q2", "2026Q3", "2026Q4");
    assertThat(java.points().get(0).heatIndex()).isCloseTo(75.0, within(1e-9));
    assertThat(java.points().get(1).heatIndex()).isNull();
    assertThat(java.points().get(2).heatIndex()).isCloseTo(90.0, within(1e-9));
    assertThat(java.points().get(3).heatIndex()).isNull();
    assertThat(vo.series().get(1).tagName()).isEqualTo("Python");
    assertThat(vo.series().get(1).points().get(0).heatIndex()).isCloseTo(29.3, within(1e-9));
    assertThat(vo.dataScopeLabel()).isEqualTo("去重有效职位数");
  }

  @Test
  @DisplayName("AC-43 热度均值与上升/下降技能个数统计（同比 >0 上升、<0 下降）")
  void ac43_summaryAverageAndRisingFallingCounts() {
    stubHappyPath();

    SkillTrendVO.Summary summary = service.skillTrend(filter()).summary();

    assertThat(summary.avgHeatIndex()).isCloseTo(35.8, within(1e-9));
    assertThat(summary.risingTagCount()).isEqualTo(1);
    assertThat(summary.fallingTagCount()).isEqualTo(1);
    assertThat(summary.distinctTagCount()).isEqualTo(3);
  }

  @Test
  @DisplayName("AC-43 明细含热度指数/同比/关联岗位数/主要岗位/课程覆盖率/更新提示")
  void ac43_detailsWithJobsAndCourseCoverage() {
    stubHappyPath();

    List<SkillTrendVO.SkillDetail> details = service.skillTrend(filter()).details();

    assertThat(details).extracting(SkillTrendVO.SkillDetail::tagName)
        .containsExactly("Java", "Python", "Go");
    SkillTrendVO.SkillDetail java = details.get(0);
    assertThat(java.heatIndex()).isCloseTo(67.5, within(1e-9));
    assertThat(java.yoy()).isCloseTo(25.0, within(1e-9));
    assertThat(java.relatedJobCount()).isEqualTo(4);
    assertThat(java.mainJobs()).containsExactly("Java开发", "后端开发", "架构师");
    assertThat(java.courseCoverage()).isEqualTo("课程补强");
    assertThat(java.updateHint()).isEqualTo("课程已覆盖但岗位需求上升，建议补强课程内容");

    SkillTrendVO.SkillDetail go = details.get(2);
    assertThat(go.relatedJobCount()).isZero();
    assertThat(go.mainJobs()).isEmpty();
    assertThat(go.courseCoverage()).isNull();
    assertThat(go.updateHint()).isNull();
  }

  @Test
  @DisplayName("AC-43 筛选范围无技能标签：明细为空、热度均值 null，不伪造")
  void ac43_noTagsReturnsExplicitEmpty() {
    when(skillRankingMapper.listTagStats(any())).thenReturn(List.of());
    when(skillRankingMapper.listTagFrequency(any())).thenReturn(List.of());
    when(skillRankingMapper.averageSalary(any())).thenReturn(null);
    when(skillTrendMapper.listTagJobNames(any())).thenReturn(List.of());
    when(courseClient.updatePrompts()).thenReturn(List.of());

    SkillTrendVO vo = service.skillTrend(filter());

    assertThat(vo.series()).isEmpty();
    assertThat(vo.details()).isEmpty();
    assertThat(vo.summary().avgHeatIndex()).isNull();
    assertThat(vo.summary().distinctTagCount()).isZero();
  }

  @Test
  @DisplayName("UH-17 课程侧不可用：503 显式失败，不返回空覆盖率蒙混")
  void uh17_courseUnavailableThrows503() {
    when(skillRankingMapper.listTagStats(any())).thenReturn(List.of());
    when(skillRankingMapper.listTagFrequency(any())).thenReturn(List.of());
    when(skillRankingMapper.averageSalary(any())).thenReturn(null);
    when(skillTrendMapper.listTagJobNames(any())).thenReturn(List.of());
    when(courseClient.updatePrompts()).thenThrow(new RuntimeException("course down"));

    assertThatThrownBy(() -> service.skillTrend(filter()))
        .isInstanceOfSatisfying(ApiException.class,
            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
  }

  /** 全周期（第 1 次）+ Q1~Q4（第 2~5 次）按调用顺序桩定。 */
  private void stubHappyPath() {
    when(skillRankingMapper.listTagStats(any())).thenReturn(
        List.of(new SkillTagStat(1L, "Java", 100L, 20000.0),
            new SkillTagStat(2L, "Python", 50L, 16000.0),
            new SkillTagStat(3L, "Go", 10L, null)),
        List.of(new SkillTagStat(1L, "Java", 30L, 20000.0),
            new SkillTagStat(2L, "Python", 10L, 16000.0),
            new SkillTagStat(3L, "Go", 2L, null)),
        List.of(),
        List.of(new SkillTagStat(1L, "Java", 40L, 20000.0)),
        List.of());
    when(skillRankingMapper.listTagFrequency(any())).thenReturn(
        List.of(new TagFrequencyCount(1L, 80L),
            new TagFrequencyCount(2L, 60L),
            new TagFrequencyCount(3L, 10L)),
        List.of(new TagFrequencyCount(1L, 20L),
            new TagFrequencyCount(2L, 10L),
            new TagFrequencyCount(3L, 2L)),
        List.of(),
        List.of(new TagFrequencyCount(1L, 20L)),
        List.of());
    when(skillRankingMapper.averageSalary(any())).thenReturn(
        15000.0, 15000.0, null, 15000.0, null);

    when(skillTrendMapper.listTagJobNames(any())).thenReturn(List.of(
        new TagJobNameCount(1L, "Java开发", 10L),
        new TagJobNameCount(1L, "后端开发", 6L),
        new TagJobNameCount(1L, "架构师", 3L),
        new TagJobNameCount(1L, "平台开发", 1L),
        new TagJobNameCount(2L, "数据开发", 5L)));

    when(courseClient.updatePrompts()).thenReturn(List.of(
        new CourseUpdatePromptVO("Java", "Java", 25.0, "课程补强",
            "课程已覆盖但岗位需求上升，建议补强课程内容", true, true),
        new CourseUpdatePromptVO("Python", "Python", -10.0, "覆盖充分",
            "课程覆盖充分，建议维持现状", false, false)));
  }

  private static DashboardFilter filter() {
    return new DashboardFilter(PeriodType.YEAR, "2026", null, null, null);
  }
}
