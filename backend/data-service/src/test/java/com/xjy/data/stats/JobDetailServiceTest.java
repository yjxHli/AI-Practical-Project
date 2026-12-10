package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.JobDetailMapper;
import com.xjy.data.model.JobDetailVO;
import com.xjy.data.model.JobNameDemandCount;
import com.xjy.data.model.JobNameFamilyCount;
import com.xjy.data.model.JobNameSkillCount;
import com.xjy.data.model.PageVO;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * T170 岗位需求明细口径测试（AC-37）。
 * 全部岗位按需求量降序分页；同比=该岗位需求量同比增速（无法计算显式标注）；核心技能要求 Top 3；
 * 紧缺指数=需求量分位×60% + 同比增速分位×40%，状态阈值 ≥80 紧缺 / 60~79 关注 / <60 平稳。
 * Implements: spec.md#REQ-35、AC-37；plan.md#3.2 `/api/v1/dashboard/job-details`。
 */
@DisplayName("JobDetailService 岗位需求明细（AC-37）")
class JobDetailServiceTest {

  private JobDetailMapper jobDetailMapper;
  private JobDetailService service;

  @BeforeEach
  void setUp() {
    jobDetailMapper = mock(JobDetailMapper.class);
    service = new JobDetailService(jobDetailMapper);
  }

  @Test
  @DisplayName("AC-37 按需求量降序分页；同比按岗位需求量计算；核心技能取 Top 3")
  void ac37_returnsPagedJobDetailsWithYoyAndCoreSkills() {
    List<String> pageJobNames = List.of("Java开发", "测试工程师");
    when(jobDetailMapper.countJobNames(currentCriteria())).thenReturn(5L);
    when(jobDetailMapper.listJobDemandCounts(currentCriteria(), 0, 2)).thenReturn(List.of(
        new JobNameDemandCount("Java开发", 100),
        new JobNameDemandCount("测试工程师", 40)));
    when(jobDetailMapper.listAllJobDemandCounts(currentCriteria())).thenReturn(List.of(
        new JobNameDemandCount("Java开发", 100),
        new JobNameDemandCount("测试工程师", 40),
        new JobNameDemandCount("运维工程师", 10)));
    when(jobDetailMapper.listJobDemandCountsByNames(eq(previousCriteria()), anyList()))
        .thenReturn(List.of(new JobNameDemandCount("Java开发", 80)));
    when(jobDetailMapper.listCoreSkills(currentCriteria(), pageJobNames)).thenReturn(List.of(
        new JobNameSkillCount("Java开发", "Java", 30),
        new JobNameSkillCount("Java开发", "Spring", 20),
        new JobNameSkillCount("Java开发", "MySQL", 15),
        new JobNameSkillCount("Java开发", "Redis", 5),
        new JobNameSkillCount("测试工程师", "Selenium", 10)));
    when(jobDetailMapper.listJobFamilies(currentCriteria(), pageJobNames)).thenReturn(List.of(
        new JobNameFamilyCount("Java开发", "SOFTWARE_RD", 100L),
        new JobNameFamilyCount("测试工程师", "TEST_OPS", 40L)));

    PageVO<JobDetailVO> page = service.jobDetails(filter(), 1, 2);

    assertThat(page.total()).isEqualTo(5);
    assertThat(page.records()).hasSize(2);
    JobDetailVO first = page.records().get(0);
    assertThat(first.jobName()).isEqualTo("Java开发");
    assertThat(first.jobFamily()).isEqualTo("软件研发");
    assertThat(first.demandCount()).isEqualTo(100);
    assertThat(first.yoy().computable()).isTrue();
    assertThat(first.yoy().percent()).isCloseTo(25.0, within(1e-9));
    assertThat(first.coreSkills()).containsExactly("Java", "Spring", "MySQL");
    assertThat(first.shortageIndex()).isEqualTo(80.0);
    assertThat(first.shortageStatus()).isEqualTo("紧缺");
    JobDetailVO second = page.records().get(1);
    assertThat(second.jobName()).isEqualTo("测试工程师");
    assertThat(second.jobFamily()).isEqualTo("测试运维");
    assertThat(second.yoy().computable()).isFalse();
    assertThat(second.yoy().percent()).isNull();
    assertThat(second.coreSkills()).containsExactly("Selenium");
    assertThat(second.shortageIndex()).isCloseTo(33.3, within(0.1));
    assertThat(second.shortageStatus()).isEqualTo("平稳");

    verify(jobDetailMapper).countJobNames(currentCriteria());
    verify(jobDetailMapper).listJobDemandCounts(currentCriteria(), 0, 2);
  }

  @Test
  @DisplayName("AC-37 响应包含岗位族、紧缺指数与状态字段")
  void ac37_hasJobFamilyAndShortageFields() {
    List<String> components = Arrays.stream(JobDetailVO.class.getRecordComponents())
        .map(component -> component.getName())
        .toList();

    assertThat(components).containsExactly(
        "jobName", "jobFamily", "demandCount", "yoy", "coreSkills",
        "shortageIndex", "shortageStatus");
  }

  @Test
  @DisplayName("AC-37 翻页偏移量按 (page-1)×size 计算；超过总页数时返回空记录但保留总数")
  void ac37_pageOffsetAndEmptyPage() {
    when(jobDetailMapper.countJobNames(currentCriteria())).thenReturn(5L);
    when(jobDetailMapper.listJobDemandCounts(currentCriteria(), 20, 20)).thenReturn(List.of());

    PageVO<JobDetailVO> page = service.jobDetails(filter(), 2, 20);

    assertThat(page.total()).isEqualTo(5);
    assertThat(page.records()).isEmpty();
    verify(jobDetailMapper, never()).listCoreSkills(org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.any());
  }

  @Test
  @DisplayName("AC-37 筛选范围无岗位数据：不查明细，返回空分页")
  void ac37_emptyScopeSkipsDetailQuery() {
    when(jobDetailMapper.countJobNames(currentCriteria())).thenReturn(0L);

    PageVO<JobDetailVO> page = service.jobDetails(filter(), 1, 20);

    assertThat(page.total()).isZero();
    assertThat(page.records()).isEmpty();
    verify(jobDetailMapper, never()).listJobDemandCounts(org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
  }

  @ParameterizedTest(name = "page={0}, size={1} 显式拒绝")
  @CsvSource({"0,20", "-1,20", "1,0", "1,101"})
  @DisplayName("AC-37 分页参数非法：显式 400（PARAM_INVALID）")
  void ac37_invalidPagingIsRejected(int page, int size) {
    assertThatThrownBy(() -> service.jobDetails(filter(), page, size))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
  }

  private static DashboardFilter filter() {
    return new DashboardFilter(DashboardFilter.PeriodType.QUARTER, "2026Q3",
        "江苏省", "互联网", "SOFTWARE_RD");
  }

  private static StatsCriteria currentCriteria() {
    return new StatsCriteria(Scope.EFFECTIVE_JOB, LocalDate.of(2026, 7, 1),
        LocalDate.of(2026, 9, 30), "江苏省", "互联网", "SOFTWARE_RD");
  }

  private static StatsCriteria previousCriteria() {
    return new StatsCriteria(Scope.EFFECTIVE_JOB, LocalDate.of(2025, 7, 1),
        LocalDate.of(2025, 9, 30), "江苏省", "互联网", "SOFTWARE_RD");
  }
}
