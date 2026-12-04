package com.xjy.data.stats;

import com.xjy.data.mapper.JobDetailMapper;
import com.xjy.data.mapper.JobStructureMapper;
import com.xjy.data.mapper.RegionCompareMapper;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.model.CityAvgSalary;
import com.xjy.data.model.CityJobCount;
import com.xjy.data.model.JobNameDemandCount;
import com.xjy.data.model.JobNameSalary;
import com.xjy.data.model.JobNameSkillCount;
import com.xjy.data.model.JobStructureVO;
import com.xjy.data.model.JobStructureVO.CoreSkill;
import com.xjy.data.model.QuarterJobSalary;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 岗位需求结构服务：季度有效职位数+平均月薪组合图、城市需求 TOP6、岗位需求明细与紧缺指数。
 * 紧缺指数=100×(0.6×需求量归一+0.4×薪资溢价归一)，状态阈值 ≥70 紧缺/≥40 关注/<40 平稳。
 * 统计口径统一经 StatsQueryPolicy（AD-09）；筛选范围无数据时各区块为空、不伪造。
 * Implements: spec.md#REQ-41、AC-42；plan.md#3.2 `/api/v1/analysis/job-structure`（v3.35.0）。
 */
@Service
public class JobStructureService {

    static final String DATA_SCOPE_LABEL = "去重有效职位数";
    static final int TOP_CITIES = 6;
    static final int CORE_SKILL_LIMIT = 3;
    static final double DEMAND_WEIGHT = 0.6;
    static final double SALARY_WEIGHT = 0.4;
    static final double SHORTAGE_THRESHOLD = 70.0;
    static final double WATCH_THRESHOLD = 40.0;
    static final String STATUS_SHORTAGE = "紧缺";
    static final String STATUS_WATCH = "关注";
    static final String STATUS_STABLE = "平稳";

    private final JobStructureMapper jobStructureMapper;
    private final JobDetailMapper jobDetailMapper;
    private final RegionCompareMapper regionCompareMapper;
    private final SkillRankingMapper skillRankingMapper;

    public JobStructureService(JobStructureMapper jobStructureMapper,
                               JobDetailMapper jobDetailMapper,
                               RegionCompareMapper regionCompareMapper,
                               SkillRankingMapper skillRankingMapper) {
        this.jobStructureMapper = jobStructureMapper;
        this.jobDetailMapper = jobDetailMapper;
        this.regionCompareMapper = regionCompareMapper;
        this.skillRankingMapper = skillRankingMapper;
    }

    public JobStructureVO jobStructure(DashboardFilter filter, Double scarcityThreshold,
                                       String jobName, Long skillTagId) {
        validateThreshold(scarcityThreshold);
        validateSkillTagId(skillTagId);
        LocalDate start = filter.periodStart();
        LocalDate end = filter.periodEnd();
        StatsCriteria current = StatsCriteria.of(Scope.EFFECTIVE_JOB, start, end, filter);
        StatsCriteria previous = StatsCriteria.of(
            Scope.EFFECTIVE_JOB, start.minusYears(1), end.minusYears(1), filter);

        return new JobStructureVO(
            combo(filter),
            cityDistribution(current, previous),
            jobs(current, previous, scarcityThreshold, normalize(jobName), skillTagId),
            DATA_SCOPE_LABEL);
    }

    /** 组合图：所选年/近四个季度 4 个连续季度的有效职位数与平均月薪，缺失季度补 0 / null。 */
    private JobStructureVO.SalaryCombo combo(DashboardFilter filter) {
        LocalDate rangeStart;
        LocalDate rangeEnd;
        if (filter.rollingFourQuarters()) {
            rangeStart = filter.periodStart();
            rangeEnd = filter.periodEnd();
        } else {
            int year = filter.periodEnd().getYear();
            rangeStart = LocalDate.of(year, 1, 1);
            rangeEnd = LocalDate.of(year, 12, 31);
        }
        StatsCriteria criteria = StatsCriteria.of(
            Scope.EFFECTIVE_JOB, rangeStart, rangeEnd, filter);

        Map<Integer, QuarterJobSalary> byQuarter = new HashMap<>();
        for (QuarterJobSalary row : nullSafe(jobStructureMapper.listQuarterJobSalary(criteria))) {
            byQuarter.put(row.getQuarter(), row);
        }

        LocalDate firstQuarter = LocalDate.of(
            rangeStart.getYear(), (rangeStart.getMonthValue() - 1) / 3 * 3 + 1, 1);
        List<JobStructureVO.QuarterPoint> points = new ArrayList<>(4);
        for (int index = 0; index < 4; index++) {
            LocalDate quarterStart = firstQuarter.plusMonths(3L * index);
            int quarter = (quarterStart.getMonthValue() - 1) / 3 + 1;
            QuarterJobSalary row = byQuarter.get(quarter);
            points.add(new JobStructureVO.QuarterPoint(
                quarterStart.getYear() + "Q" + quarter,
                row == null ? 0L : row.getJobCount(),
                row == null ? null : row.getAvgSalary()));
        }
        return new JobStructureVO.SalaryCombo(points);
    }

    /** 城市分布：TOP6 按需求量降序，占比=占范围有效职位总数；最高增速在 TOP6 中取上年同期>0 者。 */
    private JobStructureVO.CityDistribution cityDistribution(
        StatsCriteria current, StatsCriteria previous) {

        List<CityJobCount> rows = nullSafe(regionCompareMapper.listCityJobCounts(current)).stream()
            .filter(row -> row.getCity() != null && !row.getCity().isBlank())
            .sorted(Comparator.comparingLong(CityJobCount::getCount).reversed()
                .thenComparing(CityJobCount::getCity))
            .limit(TOP_CITIES)
            .toList();

        if (rows.isEmpty()) {
            return new JobStructureVO.CityDistribution(
                List.of(), null, null, null, null, null);
        }

        long total = rows.stream().mapToLong(CityJobCount::getCount).sum();
        Map<String, Long> previousCounts = new HashMap<>();
        for (CityJobCount row : nullSafe(regionCompareMapper.listCityJobCounts(previous))) {
            previousCounts.merge(row.getCity(), row.getCount(), Long::sum);
        }

        List<JobStructureVO.CityShare> topCities = new ArrayList<>(rows.size());
        for (CityJobCount row : rows) {
            Double share = total <= 0 ? null : round1(row.getCount() * 100.0 / total);
            topCities.add(new JobStructureVO.CityShare(row.getCity(), row.getCount(), share));
        }

        String highestDemandCity = rows.isEmpty() ? null : rows.get(0).getCity();
        String highestGrowthCity = null;
        Double highestGrowthPercent = null;
        for (CityJobCount row : rows) {
            Long previousCount = previousCounts.get(row.getCity());
            if (previousCount == null || previousCount <= 0) {
                continue;
            }
            double growth = (row.getCount() - previousCount) * 100.0 / previousCount;
            if (highestGrowthPercent == null || growth > highestGrowthPercent) {
                highestGrowthPercent = growth;
                highestGrowthCity = row.getCity();
            }
        }
        Map<String, Double> citySalaries = new HashMap<>();
        for (CityAvgSalary row : nullSafe(regionCompareMapper.listCityAvgSalaries(current))) {
            if (row.getCity() != null && row.getAvgSalary() != null) {
                citySalaries.put(row.getCity(), row.getAvgSalary().doubleValue());
            }
        }
        String highestSalaryCity = null;
        Double highestSalary = null;
        for (CityJobCount row : rows) {
            Double salary = citySalaries.get(row.getCity());
            if (salary != null && (highestSalary == null || salary > highestSalary)) {
                highestSalary = salary;
                highestSalaryCity = row.getCity();
            }
        }
        return new JobStructureVO.CityDistribution(
            topCities, highestDemandCity, highestGrowthCity,
            highestGrowthPercent == null ? null : round1(highestGrowthPercent),
            highestSalaryCity, highestSalary == null ? null : round1(highestSalary));
    }

    /** 岗位明细：全量聚合岗位，按阈值筛选与岗位/技能下钻，紧缺指数 0-100。 */
    private List<JobStructureVO.JobStructureItem> jobs(
        StatsCriteria current, StatsCriteria previous, Double scarcityThreshold,
        String jobName, Long skillTagId) {

        List<JobNameDemandCount> rows = new ArrayList<>(
            nullSafe(jobStructureMapper.listAllJobDemandCounts(current)));
        if (skillTagId != null) {
            Set<String> allowed = new HashSet<>(
                nullSafe(jobStructureMapper.listJobNamesBySkill(current, skillTagId)));
            rows.removeIf(row -> !allowed.contains(row.getJobName()));
        }
        if (jobName != null) {
            rows.removeIf(row -> !jobName.equals(row.getJobName()));
        }
        if (rows.isEmpty()) {
            return List.of();
        }

        List<String> jobNames = rows.stream().map(JobNameDemandCount::getJobName).toList();
        Map<String, Long> previousCounts = new HashMap<>();
        for (JobNameDemandCount row : nullSafe(
                jobDetailMapper.listJobDemandCountsByNames(previous, jobNames))) {
            previousCounts.put(row.getJobName(), row.getCount());
        }
        Map<String, Double> salaries = new HashMap<>();
        for (JobNameSalary row : nullSafe(jobStructureMapper.listJobAvgSalaries(current))) {
            salaries.put(row.getJobName(), row.getAvgSalary());
        }
        Map<String, List<CoreSkill>> coreSkills = coreSkills(current, jobNames);
        Double overallAvgSalary = skillRankingMapper.averageSalary(current);

        long maxDemand = rows.stream().mapToLong(JobNameDemandCount::getCount).max().orElse(0L);
        List<JobStructureVO.JobStructureItem> items = new ArrayList<>(rows.size());
        for (JobNameDemandCount row : rows) {
            Double avgSalary = salaries.get(row.getJobName());
            Double scarcity = scarcityIndex(
                row.getCount(), avgSalary, maxDemand, overallAvgSalary);
            if (scarcityThreshold != null && (scarcity == null || scarcity < scarcityThreshold)) {
                continue;
            }
            List<CoreSkill> skillTags = coreSkills.getOrDefault(row.getJobName(), List.of());
            items.add(new JobStructureVO.JobStructureItem(
                row.getJobName(),
                row.getCount(),
                StatsCalculator.yoy(row.getCount(), previousCounts.get(row.getJobName())),
                avgSalary,
                skillTags.stream().map(CoreSkill::tagName).toList(),
                skillTags,
                scarcity,
                scarcity == null ? null : scarcityStatus(scarcity)));
        }
        return items;
    }

    /** 紧缺指数=f(需求量归一 0.6 + 薪资溢价归一 0.4)，截断 0-100 保留 1 位小数。 */
    private static Double scarcityIndex(long demand, Double avgSalary, long maxDemand,
                                        Double overallAvgSalary) {
        if (maxDemand <= 0) {
            return null;
        }
        double demandNorm = Math.min(1.0, (double) demand / maxDemand);
        double salaryNorm = 0.0;
        if (avgSalary != null && overallAvgSalary != null && overallAvgSalary > 0) {
            salaryNorm = clamp(avgSalary / overallAvgSalary / 2.0, 0.0, 1.0);
        }
        double index = 100.0 * (DEMAND_WEIGHT * demandNorm + SALARY_WEIGHT * salaryNorm);
        return round1(clamp(index, 0.0, 100.0));
    }

    private static String scarcityStatus(double index) {
        if (index >= SHORTAGE_THRESHOLD) {
            return STATUS_SHORTAGE;
        }
        return index >= WATCH_THRESHOLD ? STATUS_WATCH : STATUS_STABLE;
    }

    /** 核心技能：按查询返回计数降序取前 3 个标准技能标签（含 tagId，供技能下钻）。 */
    private Map<String, List<CoreSkill>> coreSkills(StatsCriteria current, List<String> jobNames) {
        Map<String, List<CoreSkill>> grouped = new LinkedHashMap<>();
        for (JobNameSkillCount row : nullSafe(
                jobDetailMapper.listCoreSkills(current, jobNames))) {
            List<CoreSkill> skills = grouped.computeIfAbsent(row.getJobName(),
                key -> new ArrayList<>(CORE_SKILL_LIMIT));
            if (skills.size() < CORE_SKILL_LIMIT
                && skills.stream().noneMatch(skill -> skill.tagName().equals(row.getSkillName()))) {
                skills.add(new CoreSkill(row.getTagId(), row.getSkillName()));
            }
        }
        return grouped;
    }

    private static void validateThreshold(Double scarcityThreshold) {
        if (scarcityThreshold != null
            && (scarcityThreshold < 0 || scarcityThreshold > 100)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                "紧缺指数阈值必须在 0~100: " + scarcityThreshold);
        }
    }

    private static void validateSkillTagId(Long skillTagId) {
        if (skillTagId != null && skillTagId <= 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "技能标签 id 必须>0: " + skillTagId);
        }
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static <T> List<T> nullSafe(List<T> rows) {
        return rows == null ? List.of() : rows;
    }
}
