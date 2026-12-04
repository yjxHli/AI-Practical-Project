package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.xjy.data.client.CourseClient;
import com.xjy.data.mapper.JobStructureMapper;
import com.xjy.data.mapper.SkillJobPairMapper;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.mapper.SkillTrendMapper;
import com.xjy.data.model.CourseUpdatePromptVO;
import com.xjy.data.model.JobNameDemandCount;
import com.xjy.data.model.MatrixVO;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.TagJobNameCount;
import com.xjy.data.model.TagPairCount;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T227 技能-岗位关联口径测试（AC-44）：0-1 矩阵、三类洞察、能力组合层级与建议、无数据显式。
 * 矩阵系数=岗位记录中包含该技能的比例；组合关联度=Jaccard（共同岗位÷并集岗位）。
 * Implements: spec.md#REQ-43、AC-44；plan.md#3.2 `/api/v1/analysis/skill-job-matrix`（v3.37.0）。
 */
@DisplayName("SkillJobMatrixService 技能-岗位关联（AC-44）")
class SkillJobMatrixServiceTest {

  private SkillRankingMapper skillRankingMapper;
  private SkillTrendMapper skillTrendMapper;
  private JobStructureMapper jobStructureMapper;
  private SkillJobPairMapper skillJobPairMapper;
  private CourseClient courseClient;
  private SkillJobMatrixService service;

  @BeforeEach
  void setUp() {
    skillRankingMapper = mock(SkillRankingMapper.class);
    skillTrendMapper = mock(SkillTrendMapper.class);
    jobStructureMapper = mock(JobStructureMapper.class);
    skillJobPairMapper = mock(SkillJobPairMapper.class);
    courseClient = mock(CourseClient.class);
    service = new SkillJobMatrixService(skillRankingMapper, skillTrendMapper,
        jobStructureMapper, skillJobPairMapper, courseClient);
  }

  @Test
  @DisplayName("AC-44 矩阵系数=岗位内技能记录数÷岗位需求量（0-1，2 位小数）")
  void ac44_matrixCoefficient() {
    stubHappyPath();

    MatrixVO vo = service.matrix(filter());

    assertThat(vo.skills()).extracting(MatrixVO.SkillRef::tagName)
        .containsExactly("Java", "Python", "Go");
    assertThat(vo.jobs()).containsExactly("Java开发", "数据开发");
    assertThat(vo.rows()).hasSize(3);
    assertThat(vo.rows().get(0).values()).containsExactly(0.8, 0.2);
    assertThat(vo.rows().get(1).values()).containsExactly(0.4, 1.0);
    assertThat(vo.rows().get(2).values()).containsExactly(0.0, 0.0);
    assertThat(vo.dataScopeLabel()).isEqualTo("去重有效职位数");
  }

  @Test
  @DisplayName("AC-44 关联洞察：最强技能组合（Jaccard）/课程联动优化/弱关联提示")
  void ac44_insights() {
    stubHappyPath();

    List<MatrixVO.Insight> insights = service.matrix(filter()).insights();

    assertThat(insights).hasSize(3);
    MatrixVO.Insight strongest = insights.get(0);
    assertThat(strongest.type()).isEqualTo("最强技能组合");
    assertThat(strongest.id()).isEqualTo("PAIR-1-2");
    assertThat(strongest.title()).isEqualTo("Java + Python");
    assertThat(strongest.content()).contains("关联度 0.33");

    MatrixVO.Insight course = insights.get(1);
    assertThat(course.type()).isEqualTo("课程联动优化");
    assertThat(course.id()).isEqualTo("COURSE-Python");
    assertThat(course.title()).isEqualTo("Python");
    assertThat(course.content()).isEqualTo("课程未覆盖该技能，建议评估后补充课程内容");

    MatrixVO.Insight weak = insights.get(2);
    assertThat(weak.type()).isEqualTo("弱关联提示");
    assertThat(weak.id()).isEqualTo("WEAK-3");
    assertThat(weak.title()).isEqualTo("Go");
    assertThat(weak.content()).contains("0.00");
  }

  @Test
  @DisplayName("AC-44 能力组合清单：关联度与岗位覆盖，层级≥0.6 核心/≥0.3 进阶/其余专业")
  void ac44_combinationLevelsAndSuggestion() {
    stubHappyPath();

    List<MatrixVO.AbilityCombination> combinations =
        service.matrix(filter()).combinations();

    assertThat(combinations).isNotEmpty();
    MatrixVO.AbilityCombination first = combinations.get(0);
    assertThat(first.combination()).isEqualTo("Java + Python");
    assertThat(first.association()).isCloseTo(0.33, within(1e-9));
    assertThat(first.jobCoveragePercent()).isCloseTo(50.0, within(1e-9));
    assertThat(first.mainJobs()).containsExactly("Java开发", "数据开发");
    assertThat(first.level()).isEqualTo("进阶能力");
    assertThat(first.suggestion()).isNotBlank();
  }

  @Test
  @DisplayName("AC-44 能力层级三档：表格驱动核心/进阶/专业及对应建设建议")
  void ac44_levelTableDriven() {
    when(skillRankingMapper.listTagStats(any())).thenReturn(List.of(
        stat(10L, "A", 10L), stat(11L, "B", 10L), stat(12L, "G", 4L),
        stat(13L, "H", 3L), stat(14L, "M", 3L), stat(15L, "N", 2L)));
    when(jobStructureMapper.listAllJobDemandCounts(any())).thenReturn(List.of(
        demand("X", 10L), demand("Y", 5L), demand("Z", 5L), demand("W", 2L)));
    when(skillTrendMapper.listTagJobNames(any())).thenReturn(List.of(
        job(10L, "X", 10L), job(11L, "X", 10L),
        job(12L, "X", 4L), job(12L, "Y", 2L),
        job(13L, "Y", 1L), job(13L, "Z", 2L),
        job(14L, "X", 3L), job(14L, "Y", 2L),
        job(15L, "X", 1L), job(15L, "Z", 2L), job(15L, "W", 1L)));
    when(skillJobPairMapper.listTagPairs(any())).thenReturn(List.of(
        new TagPairCount(10L, 11L, 1L),
        new TagPairCount(12L, 13L, 1L),
        new TagPairCount(14L, 15L, 1L)));
    when(courseClient.updatePrompts()).thenReturn(List.of());

    Map<String, String> levels = service.matrix(filter()).combinations().stream()
        .collect(Collectors.toMap(MatrixVO.AbilityCombination::combination,
            MatrixVO.AbilityCombination::level));

    assertThat(levels).containsEntry("A + B", "核心能力");
    assertThat(levels).containsEntry("G + H", "进阶能力");
    assertThat(levels).containsEntry("M + N", "专业能力");
    assertThat(service.matrix(filter()).combinations())
        .allSatisfy(item -> assertThat(item.suggestion()).isNotBlank());
  }

  @Test
  @DisplayName("AC-44 无数据维度显式\"无数据\"，不伪造矩阵与组合")
  void ac44_noDataExplicit() {
    when(skillRankingMapper.listTagStats(any())).thenReturn(List.of());
    when(jobStructureMapper.listAllJobDemandCounts(any())).thenReturn(List.of());
    when(skillTrendMapper.listTagJobNames(any())).thenReturn(List.of());
    when(skillJobPairMapper.listTagPairs(any())).thenReturn(List.of());
    when(courseClient.updatePrompts()).thenReturn(List.of());

    MatrixVO vo = service.matrix(filter());

    assertThat(vo.skills()).isEmpty();
    assertThat(vo.jobs()).isEmpty();
    assertThat(vo.rows()).isEmpty();
    assertThat(vo.combinations()).isEmpty();
    assertThat(vo.insights()).hasSize(3)
        .allSatisfy(insight -> assertThat(insight.content()).isEqualTo("无数据"));
  }

  private void stubHappyPath() {
    when(skillRankingMapper.listTagStats(any())).thenReturn(List.of(
        stat(1L, "Java", 9L), stat(2L, "Python", 8L), stat(3L, "Go", 1L)));
    when(jobStructureMapper.listAllJobDemandCounts(any())).thenReturn(List.of(
        demand("Java开发", 10L), demand("数据开发", 5L)));
    when(skillTrendMapper.listTagJobNames(any())).thenReturn(List.of(
        job(1L, "Java开发", 8L), job(1L, "数据开发", 1L),
        job(2L, "Java开发", 4L), job(2L, "数据开发", 5L)));
    when(skillJobPairMapper.listTagPairs(any())).thenReturn(List.of(
        new TagPairCount(1L, 2L, 1L)));
    when(courseClient.updatePrompts()).thenReturn(List.of(
        new CourseUpdatePromptVO("Java", "Java", 25.0, "课程补强",
            "课程已覆盖但岗位需求上升，建议补强课程内容", true, true),
        new CourseUpdatePromptVO("Python", "Python", -10.0, "建议增补",
            "课程未覆盖该技能，建议评估后补充课程内容", true, false)));
  }

  private static SkillTagStat stat(Long tagId, String name, long frequency) {
    return new SkillTagStat(tagId, name, frequency, 20000.0);
  }

  private static JobNameDemandCount demand(String name, long count) {
    return new JobNameDemandCount(name, count);
  }

  private static TagJobNameCount job(Long tagId, String name, long count) {
    return new TagJobNameCount(tagId, name, count);
  }

  private static DashboardFilter filter() {
    return new DashboardFilter(PeriodType.YEAR, "2026", null, null, null);
  }
}
