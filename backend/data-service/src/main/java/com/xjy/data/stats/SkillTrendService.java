package com.xjy.data.stats;

import com.xjy.data.client.CourseClient;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.mapper.SkillTrendMapper;
import com.xjy.data.model.CourseUpdatePromptVO;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.SkillTrendVO;
import com.xjy.data.model.TagFrequencyCount;
import com.xjy.data.model.TagJobNameCount;
import com.xjy.data.service.SkillHeatCalculator;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 技能热度趋势服务：核心技能季度热度折线、热度均值与升降技能统计、技能明细（含课程覆盖率/更新提示）。
 * 热度复用 {@link SkillHeatCalculator}（C-09/ASM-10 与看板技能热度同口径，LABELED_JOB）；
 * 季度切片同样经 SkillRankingMapper 计算，季度无数据时显式 null；
 * 关联岗位按有效职位口径（EFFECTIVE_JOB，与岗位需求结构一致）。
 * 课程覆盖率/更新提示读取 curriculum 只读快照，按技能名称匹配；课程侧不可用显式 503（UH-17）。
 * Implements: spec.md#REQ-42、AC-43；plan.md#3.2 `/api/v1/analysis/skill-trend`（v3.36.0）。
 */
@Service
public class SkillTrendService {

    static final int CORE_SKILL_LIMIT = 5;
    static final int MAIN_JOB_LIMIT = 3;
    static final String DATA_SCOPE_LABEL = "去重有效职位数";

    private final SkillRankingMapper skillRankingMapper;
    private final SkillTrendMapper skillTrendMapper;
    private final CourseClient courseClient;
    private final SkillHeatCalculator skillHeatCalculator;

    public SkillTrendService(SkillRankingMapper skillRankingMapper,
                             SkillTrendMapper skillTrendMapper,
                             CourseClient courseClient,
                             SkillHeatCalculator skillHeatCalculator) {
        this.skillRankingMapper = skillRankingMapper;
        this.skillTrendMapper = skillTrendMapper;
        this.courseClient = courseClient;
        this.skillHeatCalculator = skillHeatCalculator;
    }

    public SkillTrendVO skillTrend(DashboardFilter filter) {
        LocalDate start = filter.periodStart();
        LocalDate end = filter.periodEnd();
        StatsCriteria current = StatsCriteria.of(Scope.LABELED_JOB, start, end, filter);
        StatsCriteria previous = StatsCriteria.of(
            Scope.LABELED_JOB, start.minusYears(1), end.minusYears(1), filter);

        List<SkillTagStat> stats = nullSafe(skillRankingMapper.listTagStats(current));
        Map<Long, Long> previousFrequency = frequencyMap(
            skillRankingMapper.listTagFrequency(previous));
        Double overallAvgSalary = skillRankingMapper.averageSalary(current);
        long maxFrequency = stats.stream().mapToLong(SkillTagStat::getFrequency).max().orElse(0L);

        List<TagHeat> heats = new ArrayList<>(stats.size());
        for (SkillTagStat stat : stats) {
            SkillHeatCalculator.Heat heat = skillHeatCalculator.compute(
                stat.getFrequency(), previousFrequency.getOrDefault(stat.getTagId(), 0L),
                stat.getAvgSalary(), maxFrequency, overallAvgSalary);
            heats.add(new TagHeat(stat.getTagId(), stat.getTagName(), stat.getFrequency(), heat));
        }
        heats.sort(Comparator
            .comparingDouble((TagHeat item) -> item.heat().heatIndex()).reversed()
            .thenComparing(Comparator.comparingLong(TagHeat::frequency).reversed())
            .thenComparing(TagHeat::tagName, Comparator.nullsLast(Comparator.naturalOrder())));

        StatsCriteria jobCriteria = StatsCriteria.of(Scope.EFFECTIVE_JOB, start, end, filter);
        return new SkillTrendVO(
            series(filter, heats),
            summary(heats),
            details(heats, jobNames(jobCriteria), coursePrompts()),
            DATA_SCOPE_LABEL);
    }

    /** 核心技能 Top5 的所选年/近四个季度 4 个连续季度热度点；某季度无该技能数据时 heatIndex 为 null。 */
    private List<SkillTrendVO.SkillSeries> series(DashboardFilter filter, List<TagHeat> heats) {
        LocalDate rangeStart = filter.rollingFourQuarters()
            ? filter.periodStart()
            : LocalDate.of(filter.periodEnd().getYear(), 1, 1);
        LocalDate firstQuarter = LocalDate.of(
            rangeStart.getYear(), (rangeStart.getMonthValue() - 1) / 3 * 3 + 1, 1);
        List<QuarterStats> quarters = new ArrayList<>(4);
        for (int index = 0; index < 4; index++) {
            LocalDate quarterStart = firstQuarter.plusMonths(3L * index);
            LocalDate quarterEnd = quarterStart.plusMonths(3).minusDays(1);
            StatsCriteria current = StatsCriteria.of(
                Scope.LABELED_JOB, quarterStart, quarterEnd, filter);
            StatsCriteria previous = StatsCriteria.of(
                Scope.LABELED_JOB, quarterStart.minusYears(1), quarterEnd.minusYears(1), filter);

            Map<Long, SkillTagStat> quarterStats = new HashMap<>();
            for (SkillTagStat row : nullSafe(skillRankingMapper.listTagStats(current))) {
                quarterStats.put(row.getTagId(), row);
            }
            long maxFrequency = quarterStats.values().stream()
                .mapToLong(SkillTagStat::getFrequency).max().orElse(0L);
            quarters.add(new QuarterStats(quarterStart, quarterStats,
                frequencyMap(skillRankingMapper.listTagFrequency(previous)),
                skillRankingMapper.averageSalary(current), maxFrequency));
        }

        List<SkillTrendVO.SkillSeries> result = new ArrayList<>();
        for (TagHeat heat : heats.stream().limit(CORE_SKILL_LIMIT).toList()) {
            List<SkillTrendVO.QuarterPoint> points = new ArrayList<>(4);
            for (QuarterStats quarter : quarters) {
                SkillTagStat stat = quarter.stats().get(heat.tagId());
                Double heatIndex = stat == null ? null : skillHeatCalculator.compute(
                    stat.getFrequency(),
                    quarter.previousFrequency().getOrDefault(heat.tagId(), 0L),
                    stat.getAvgSalary(), quarter.maxFrequency(), quarter.overallAvgSalary())
                    .heatIndex();
                points.add(new SkillTrendVO.QuarterPoint(label(quarter.start()), heatIndex));
            }
            result.add(new SkillTrendVO.SkillSeries(heat.tagId(), heat.tagName(), points));
        }
        return result;
    }

    private static String label(LocalDate quarterStart) {
        return quarterStart.getYear() + "Q" + ((quarterStart.getMonthValue() - 1) / 3 + 1);
    }

    private static SkillTrendVO.Summary summary(List<TagHeat> heats) {
        if (heats.isEmpty()) {
            return new SkillTrendVO.Summary(null, 0L, 0L, 0L);
        }
        double sum = heats.stream().mapToDouble(item -> item.heat().heatIndex()).sum();
        long rising = heats.stream().filter(item -> item.heat().yoy() > 0).count();
        long falling = heats.stream().filter(item -> item.heat().yoy() < 0).count();
        return new SkillTrendVO.Summary(round1(sum / heats.size()), rising, falling, heats.size());
    }

    private static List<SkillTrendVO.SkillDetail> details(
        List<TagHeat> heats, Map<Long, List<TagJobNameCount>> jobs,
        Map<String, CourseUpdatePromptVO> prompts) {

        List<SkillTrendVO.SkillDetail> details = new ArrayList<>(heats.size());
        for (TagHeat heat : heats) {
            List<TagJobNameCount> jobRows = jobs.getOrDefault(heat.tagId(), List.of());
            List<String> mainJobs = jobRows.stream()
                .limit(MAIN_JOB_LIMIT)
                .map(TagJobNameCount::getJobName)
                .toList();
            CourseUpdatePromptVO prompt = heat.tagName() == null
                ? null : prompts.get(heat.tagName());
            details.add(new SkillTrendVO.SkillDetail(
                heat.tagId(), heat.tagName(), heat.heat().heatIndex(), heat.heat().yoy(),
                heat.heat().newTag(), jobRows.size(), mainJobs,
                prompt == null ? null : prompt.courseCoverage(),
                prompt == null ? null : prompt.suggestionText()));
        }
        return details;
    }

    /** 关联岗位：按标签分组，组内按需求次数降序（关联岗位数=组内岗位名称去重数）。 */
    private Map<Long, List<TagJobNameCount>> jobNames(StatsCriteria criteria) {
        Map<Long, List<TagJobNameCount>> grouped = new HashMap<>();
        for (TagJobNameCount row : nullSafe(skillTrendMapper.listTagJobNames(criteria))) {
            grouped.computeIfAbsent(row.getTagId(), key -> new ArrayList<>()).add(row);
        }
        Comparator<TagJobNameCount> order = Comparator
            .comparingLong(TagJobNameCount::getCount).reversed()
            .thenComparing(TagJobNameCount::getJobName,
                Comparator.nullsLast(Comparator.naturalOrder()));
        grouped.values().forEach(rows -> rows.sort(order));
        return grouped;
    }

    /** 课程更新提示只读快照；不可用时显式 503（UH-17），按技能名称匹配。 */
    private Map<String, CourseUpdatePromptVO> coursePrompts() {
        List<CourseUpdatePromptVO> prompts;
        try {
            prompts = courseClient.updatePrompts();
        } catch (RuntimeException ex) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                "课程更新提示不可用，无法展示课程覆盖率与更新提示");
        }
        if (prompts == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                "课程更新提示不可用，无法展示课程覆盖率与更新提示");
        }
        Map<String, CourseUpdatePromptVO> byName = new HashMap<>();
        for (CourseUpdatePromptVO prompt : prompts) {
            if (prompt != null && prompt.skillName() != null) {
                byName.put(prompt.skillName(), prompt);
            }
        }
        return byName;
    }

    private static Map<Long, Long> frequencyMap(List<TagFrequencyCount> rows) {
        Map<Long, Long> frequencies = new HashMap<>();
        for (TagFrequencyCount row : nullSafe(rows)) {
            frequencies.merge(row.getTagId(), row.getFrequency(), Long::sum);
        }
        return frequencies;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static <T> List<T> nullSafe(List<T> rows) {
        return rows == null ? List.of() : rows;
    }

    private record TagHeat(Long tagId, String tagName, long frequency,
                           SkillHeatCalculator.Heat heat) {
    }

    private record QuarterStats(LocalDate start, Map<Long, SkillTagStat> stats,
                                Map<Long, Long> previousFrequency, Double overallAvgSalary,
                                long maxFrequency) {
    }
}
