package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.xjy.data.client.CourseClient;
import com.xjy.data.mapper.SkillHeatMapper;
import com.xjy.data.model.ShortageVO;
import com.xjy.data.model.SkillSnapshotVO;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import feign.FeignException;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/**
 * T160 紧缺双向指标测试（AC-19）：课程技能集（OpenFeign 课程侧快照）与筛选范围岗位技能集双向差集。
 * 岗位技能集口径=LABELED_JOB + 周期 + 区域/行业/岗位族（StatsQueryPolicy，AD-09）；跨库无 Join。
 * OpenFeign 超时/不可用显式失败并带 traceId，禁止空集合参与统计（plan.md#1.2 UH-17）。
 * Implements: spec.md#REQ-15、AC-19；plan.md#3.2 `/api/v1/dashboard/shortage`、#5.2 ④。
 */
@DisplayName("ShortageService 紧缺双向指标（AC-19/UH-17）")
class ShortageServiceTest {

  private CourseClient courseClient;
  private SkillHeatMapper skillHeatMapper;
  private StringRedisTemplate redisTemplate;
  private ValueOperations<String, String> valueOperations;
  private ShortageService shortageService;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    courseClient = mock(CourseClient.class);
    skillHeatMapper = mock(SkillHeatMapper.class);
    redisTemplate = mock(StringRedisTemplate.class);
    valueOperations = mock(ValueOperations.class);
    when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    shortageService = new ShortageService(courseClient, skillHeatMapper, redisTemplate);
  }

  static Stream<Arguments> shortageCases() {
    return Stream.of(
        Arguments.of("plan §5.2④ 课程{A,B,C} 岗位{B,C,D,E}", List.of(1L, 2L, 3L),
            List.of(2L, 3L, 4L, 5L), 1L, 2L),
        Arguments.of("课程与岗位完全一致", List.of(1L, 2L), List.of(1L, 2L), 0L, 0L),
        Arguments.of("课程为空", List.of(), List.of(1L, 2L), 0L, 2L),
        Arguments.of("岗位为空", List.of(1L, 2L), List.of(), 2L, 0L),
        Arguments.of("课程与岗位完全不重叠", List.of(1L, 2L), List.of(3L, 4L), 2L, 2L),
        Arguments.of("岗位侧重复标签只计一次", List.of(2L), List.of(1L, 1L, 2L), 0L, 1L));
  }

  @ParameterizedTest(name = "AC-19 {0} → 课程有岗位无={3}，岗位要课程无={4}")
  @MethodSource("shortageCases")
  @DisplayName("AC-19 课程有、岗位无 与 岗位要、课程无 双向数量分别展示")
  void ac19_bidirectionalShortageCounts(
      String scenario, List<Long> courseTags, List<Long> jobTags, long courseOnly, long jobOnly) {
    when(courseClient.skillSnapshot()).thenReturn(new SkillSnapshotVO(courseTags));
    when(skillHeatMapper.listStandardTagIds(any())).thenReturn(jobTags);

    ShortageVO result = shortageService.shortage(filter("2026Q3", null, null, null));

    assertThat(result.courseOnlyCount()).isEqualTo(courseOnly);
    assertThat(result.jobOnlyCount()).isEqualTo(jobOnly);
  }

  @Test
  @DisplayName("AC-19 岗位技能集使用同一筛选条件（LABELED_JOB + 周期 + 区域/行业/岗位族）")
  void ac19_jobTagSetUsesDashboardFilterCriteria() {
    DashboardFilter filter =
        new DashboardFilter(PeriodType.QUARTER, "2026Q3", "江苏省", "互联网", "SOFTWARE_RD");
    when(courseClient.skillSnapshot()).thenReturn(new SkillSnapshotVO(List.of(1L)));
    when(skillHeatMapper.listStandardTagIds(any())).thenReturn(List.of(1L));

    shortageService.shortage(filter);

    ArgumentCaptor<StatsCriteria> captor = ArgumentCaptor.forClass(StatsCriteria.class);
    verify(skillHeatMapper).listStandardTagIds(captor.capture());
    StatsCriteria criteria = captor.getValue();
    assertThat(criteria.scope()).isEqualTo(Scope.LABELED_JOB);
    assertThat(criteria.start()).isEqualTo(LocalDate.of(2026, 7, 1));
    assertThat(criteria.end()).isEqualTo(LocalDate.of(2026, 9, 30));
    assertThat(criteria.region()).isEqualTo("江苏省");
    assertThat(criteria.industry()).isEqualTo("互联网");
    assertThat(criteria.jobFamily()).isEqualTo("SOFTWARE_RD");
  }

  @Test
  @DisplayName("AC-18 紧缺项数=课程有、岗位无的数量（技能热度卡复用同一端口）")
  void ac18_shortagePortReturnsCourseOnlyCount() {
    when(courseClient.skillSnapshot()).thenReturn(new SkillSnapshotVO(List.of(1L, 2L, 3L)));
    when(skillHeatMapper.listStandardTagIds(any())).thenReturn(List.of(2L, 3L, 4L, 5L));

    assertThat(shortageService.countShortage(filter("2026Q3", null, null, null))).isEqualTo(1);
  }

  @Test
  @DisplayName("UH-17 课程服务不可用：显式 503 失败并带 traceId，不查询岗位技能集")
  void uh17_courseServiceUnavailableFailsExplicitly() {
    when(courseClient.skillSnapshot()).thenThrow(mock(FeignException.class));

    assertThatThrownBy(() -> shortageService.shortage(filter("2026Q3", null, null, null)))
        .isInstanceOfSatisfying(ApiException.class, ex -> {
          assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
          assertThat(ex.getMessage()).contains("课程服务").contains("traceId");
        });
    verifyNoInteractions(skillHeatMapper);
  }

  @Test
  @DisplayName("UH-17 课程快照返回空契约：显式失败，禁止空集合参与统计")
  void uh17_nullSnapshotFailsExplicitly() {
    when(courseClient.skillSnapshot()).thenReturn(null);

    assertThatThrownBy(() -> shortageService.shortage(filter("2026Q3", null, null, null)))
        .isInstanceOfSatisfying(ApiException.class, ex ->
            assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
    verifyNoInteractions(skillHeatMapper);
  }

  @Test
  @DisplayName("短 TTL 缓存命中：直接使用课程快照缓存，不再调用课程服务")
  void cachedSnapshotSkipsCourseService() {
    when(valueOperations.get(ShortageService.SNAPSHOT_CACHE_KEY)).thenReturn("2,3");
    when(skillHeatMapper.listStandardTagIds(any())).thenReturn(List.of(2L, 4L));

    ShortageVO result = shortageService.shortage(filter("2026Q3", null, null, null));

    assertThat(result.courseOnlyCount()).isEqualTo(1);
    assertThat(result.jobOnlyCount()).isEqualTo(1);
    verifyNoInteractions(courseClient);
  }

  @Test
  @DisplayName("缓存未命中：课程快照写入 Redis 短 TTL")
  void cacheMissWritesSnapshotWithShortTtl() {
    when(courseClient.skillSnapshot()).thenReturn(new SkillSnapshotVO(List.of(1L, 2L)));
    when(skillHeatMapper.listStandardTagIds(any())).thenReturn(List.of());

    shortageService.shortage(filter("2026Q3", null, null, null));

    verify(valueOperations).set(
        eq(ShortageService.SNAPSHOT_CACHE_KEY), eq("1,2"), eq(ShortageService.SNAPSHOT_TTL));
  }

  private static DashboardFilter filter(
      String periodValue, String region, String industry, String jobFamily) {
    return new DashboardFilter(PeriodType.QUARTER, periodValue, region, industry, jobFamily);
  }
}
