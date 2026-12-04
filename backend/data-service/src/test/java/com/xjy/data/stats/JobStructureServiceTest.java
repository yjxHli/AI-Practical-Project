package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.JobDetailMapper;
import com.xjy.data.mapper.JobStructureMapper;
import com.xjy.data.mapper.RegionCompareMapper;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.model.CityJobCount;
import com.xjy.data.model.JobNameDemandCount;
import com.xjy.data.model.JobNameSalary;
import com.xjy.data.model.JobNameSkillCount;
import com.xjy.data.model.JobStructureVO;
import com.xjy.data.model.QuarterJobSalary;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T223 岗位需求结构口径测试（AC-42）：组合图/城市 TOP6/明细紧缺指数/阈值筛选/双向下钻。
 * 紧缺指数=100×(0.6×需求量归一+0.4×薪资溢价归一)，状态阈值 ≥70 紧缺/≥40 关注/<40 平稳。
 * Implements: spec.md#REQ-41、AC-42；plan.md#3.2 `/api/v1/analysis/job-structure`（v3.35.0）。
 */
@DisplayName("JobStructureService 岗位需求结构（AC-42）")
class JobStructureServiceTest {

  private JobStructureMapper jobStructureMapper;
  private JobDetailMapper jobDetailMapper;
  private RegionCompareMapper regionCompareMapper;
  private SkillRankingMapper skillRankingMapper;
  private JobStructureService service;

  @BeforeEach
  void setUp() {
    jobStructureMapper = mock(JobStructureMapper.class);
    jobDetailMapper = mock(JobDetailMapper.class);
    regionCompareMapper = mock(RegionCompareMapper.class);
    skillRankingMapper = mock(SkillRankingMapper.class);
    service = new JobStructureService(
        jobStructureMapper, jobDetailMapper, regionCompareMapper, skillRankingMapper);
  }

  @Test
  @DisplayName("AC-42 季度组合图缺失季度补 0/null；城市 TOP6 占比与最高需求/最高增速城市")
  void ac42_comboAndCityDistribution() {
    stubHappyPath();

    JobStructureVO vo = service.jobStructure(filter(), null, null, null);

    List<JobStructureVO.QuarterPoint> quarters = vo.combo().quarters();
    assertThat(quarters).hasSize(4);
    assertThat(quarters.get(0).label()).isEqualTo("2026Q1");
    assertThat(quarters.get(0).jobCount()).isEqualTo(100);
    assertThat(quarters.get(0).avgSalary()).isEqualTo(50000.0);
    assertThat(quarters.get(2).jobCount()).isEqualTo(120);
    assertThat(quarters.get(2).avgSalary()).isNull();
    assertThat(quarters.get(3).jobCount()).isZero();
    assertThat(quarters.get(3).avgSalary()).isNull();

    JobStructureVO.CityDistribution cities = vo.cityDistribution();
    assertThat(cities.topCities()).hasSize(3);
    assertThat(cities.topCities().get(0).city()).isEqualTo("上海");
    assertThat(cities.topCities().get(0).sharePercent()).isCloseTo(58.8, within(1e-9));
    assertThat(cities.highestDemandCity()).isEqualTo("上海");
    assertThat(cities.highestGrowthCity()).isEqualTo("苏州");
    assertThat(cities.highestGrowthPercent()).isCloseTo(100.0, within(1e-9));
    assertThat(cities.highestSalaryCity()).isEqualTo("上海");
    assertThat(cities.highestSalary()).isCloseTo(21000.0, within(1e-9));
    assertThat(vo.dataScopeLabel()).isEqualTo("去重有效职位数");
  }

  @Test
  @DisplayName("AC-42 紧缺指数按需求量归一+薪资溢价归一计算，状态标签三档")
  void ac42_scarcityIndexAndStatus() {
    stubHappyPath();

    List<JobStructureVO.JobStructureItem> jobs =
        service.jobStructure(filter(), null, null, null).jobs();

    assertThat(jobs).hasSize(2);
    JobStructureVO.JobStructureItem java = jobs.get(0);
    assertThat(java.jobName()).isEqualTo("Java开发");
    assertThat(java.demandCount()).isEqualTo(100);
    assertThat(java.yoy().computable()).isTrue();
    assertThat(java.yoy().percent()).isCloseTo(25.0, within(1e-9));
    assertThat(java.avgSalary()).isEqualTo(20000.0);
    assertThat(java.coreSkills()).containsExactly("Java", "Spring", "MySQL");
    assertThat(java.coreSkillTags()).extracting(JobStructureVO.CoreSkill::tagId)
        .containsExactly(1L, 2L, 3L);
    assertThat(java.coreSkillTags()).extracting(JobStructureVO.CoreSkill::tagName)
        .containsExactly("Java", "Spring", "MySQL");
    assertThat(java.scarcityIndex()).isCloseTo(82.2, within(1e-9));
    assertThat(java.scarcityStatus()).isEqualTo("紧缺");

    JobStructureVO.JobStructureItem test = jobs.get(1);
    assertThat(test.jobName()).isEqualTo("测试工程师");
    assertThat(test.yoy().computable()).isFalse();
    assertThat(test.yoy().percent()).isNull();
    assertThat(test.scarcityIndex()).isCloseTo(40.7, within(1e-9));
    assertThat(test.scarcityStatus()).isEqualTo("关注");
  }

  @Test
  @DisplayName("AC-42 紧缺指数阈值筛选：低于阈值的岗位被过滤")
  void ac42_thresholdFiltersJobs() {
    stubHappyPath();

    List<JobStructureVO.JobStructureItem> jobs =
        service.jobStructure(filter(), 50.0, null, null).jobs();

    assertThat(jobs).extracting(JobStructureVO.JobStructureItem::jobName)
        .containsExactly("Java开发");
  }

  @Test
  @DisplayName("AC-42 岗位与技能双向下钻：jobName 与 skillTagId 过滤明细行")
  void ac42_jobAndSkillDrilldown() {
    stubHappyPath();
    when(jobStructureMapper.listJobNamesBySkill(current(), 7L))
        .thenReturn(List.of("测试工程师"));

    List<JobStructureVO.JobStructureItem> bySkill =
        service.jobStructure(filter(), null, null, 7L).jobs();
    assertThat(bySkill).extracting(JobStructureVO.JobStructureItem::jobName)
        .containsExactly("测试工程师");

    List<JobStructureVO.JobStructureItem> byJob =
        service.jobStructure(filter(), null, "Java开发", null).jobs();
    assertThat(byJob).extracting(JobStructureVO.JobStructureItem::jobName)
        .containsExactly("Java开发");
  }

  @Test
  @DisplayName("REQ-39 近四个季度：组合图按滚动 4 个连续季度输出跨年标签")
  void recentFourQuartersComboRollsAcrossYears() {
    DashboardFilter filter = new DashboardFilter(
        DashboardFilter.PeriodType.RECENT_4_QUARTERS, "2026Q3", null, null, null);
    StatsCriteria current = new StatsCriteria(Scope.EFFECTIVE_JOB,
        LocalDate.of(2025, 10, 1), LocalDate.of(2026, 9, 30), null, null, null);
    StatsCriteria previous = new StatsCriteria(Scope.EFFECTIVE_JOB,
        LocalDate.of(2024, 10, 1), LocalDate.of(2025, 9, 30), null, null, null);
    when(jobStructureMapper.listQuarterJobSalary(current)).thenReturn(List.of(
        new QuarterJobSalary(4, 70, 26000.0),
        new QuarterJobSalary(1, 100, 50000.0),
        new QuarterJobSalary(2, 80, 60000.0),
        new QuarterJobSalary(3, 120, null)));
    when(regionCompareMapper.listCityJobCounts(current)).thenReturn(List.of());
    when(regionCompareMapper.listCityJobCounts(previous)).thenReturn(List.of());
    when(jobStructureMapper.listAllJobDemandCounts(current)).thenReturn(List.of());

    JobStructureVO vo = service.jobStructure(filter, null, null, null);

    assertThat(vo.combo().quarters())
        .extracting(JobStructureVO.QuarterPoint::label)
        .containsExactly("2025Q4", "2026Q1", "2026Q2", "2026Q3");
    assertThat(vo.combo().quarters())
        .extracting(JobStructureVO.QuarterPoint::jobCount)
        .containsExactly(70L, 100L, 80L, 120L);
  }

  @Test
  @DisplayName("AC-42 筛选范围无数据：各区块为空、不查明细平均月薪")
  void ac42_emptyScope() {
    when(jobStructureMapper.listQuarterJobSalary(current())).thenReturn(List.of());
    when(regionCompareMapper.listCityJobCounts(current())).thenReturn(List.of());
    when(regionCompareMapper.listCityJobCounts(previous())).thenReturn(List.of());
    when(jobStructureMapper.listAllJobDemandCounts(current())).thenReturn(List.of());

    JobStructureVO vo = service.jobStructure(filter(), null, null, null);

    assertThat(vo.combo().quarters()).hasSize(4);
    assertThat(vo.combo().quarters()).allMatch(point -> point.jobCount() == 0
        && point.avgSalary() == null);
    assertThat(vo.cityDistribution().topCities()).isEmpty();
    assertThat(vo.cityDistribution().highestDemandCity()).isNull();
    assertThat(vo.cityDistribution().highestGrowthCity()).isNull();
    assertThat(vo.jobs()).isEmpty();
    verify(jobStructureMapper, never()).listJobAvgSalaries(any());
  }

  @Test
  @DisplayName("AC-42 阈值与技能标签参数非法：显式 400（PARAM_INVALID）")
  void ac42_invalidParamsAreRejected() {
    assertThatThrownBy(() -> service.jobStructure(filter(), 101.0, null, null))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
    assertThatThrownBy(() -> service.jobStructure(filter(), null, null, 0L))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
  }

  private void stubHappyPath() {
    when(jobStructureMapper.listQuarterJobSalary(current())).thenReturn(List.of(
        new QuarterJobSalary(1, 100, 50000.0),
        new QuarterJobSalary(2, 80, 60000.0),
        new QuarterJobSalary(3, 120, null)));
    when(regionCompareMapper.listCityJobCounts(current())).thenReturn(List.of(
        new CityJobCount("上海", 100),
        new CityJobCount("杭州", 50),
        new CityJobCount("苏州", 20)));
    when(regionCompareMapper.listCityJobCounts(previous())).thenReturn(List.of(
        new CityJobCount("上海", 80),
        new CityJobCount("杭州", 50),
        new CityJobCount("苏州", 10)));
    when(regionCompareMapper.listCityAvgSalaries(current())).thenReturn(List.of(
        new com.xjy.data.model.CityAvgSalary("上海", java.math.BigDecimal.valueOf(21000)),
        new com.xjy.data.model.CityAvgSalary("杭州", java.math.BigDecimal.valueOf(18000)),
        new com.xjy.data.model.CityAvgSalary("苏州", java.math.BigDecimal.valueOf(15000))));
    when(jobStructureMapper.listAllJobDemandCounts(current())).thenReturn(List.of(
        new JobNameDemandCount("Java开发", 100),
        new JobNameDemandCount("测试工程师", 40)));
    when(jobDetailMapper.listJobDemandCountsByNames(eq(previous()), anyList()))
        .thenReturn(List.of(new JobNameDemandCount("Java开发", 80)));
    when(jobStructureMapper.listJobAvgSalaries(current())).thenReturn(List.of(
        new JobNameSalary("Java开发", 20000.0),
        new JobNameSalary("测试工程师", 15000.0)));
    when(skillRankingMapper.averageSalary(current())).thenReturn(18000.0);
    when(jobDetailMapper.listCoreSkills(eq(current()), anyList())).thenReturn(List.of(
        new JobNameSkillCount("Java开发", 1L, "Java", 30),
        new JobNameSkillCount("Java开发", 2L, "Spring", 20),
        new JobNameSkillCount("Java开发", 3L, "MySQL", 15),
        new JobNameSkillCount("Java开发", 4L, "Redis", 5),
        new JobNameSkillCount("测试工程师", 5L, "Selenium", 10)));
  }

  private static DashboardFilter filter() {
    return new DashboardFilter(DashboardFilter.PeriodType.YEAR, "2026", null, null, null);
  }

  private static StatsCriteria current() {
    return new StatsCriteria(Scope.EFFECTIVE_JOB,
        LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null, null, null);
  }

  private static StatsCriteria previous() {
    return new StatsCriteria(Scope.EFFECTIVE_JOB,
        LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31), null, null, null);
  }
}
