package com.xjy.data.stats;

import com.xjy.data.client.CourseClient;
import com.xjy.data.mapper.JobStructureMapper;
import com.xjy.data.mapper.SkillJobPairMapper;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.mapper.SkillTrendMapper;
import com.xjy.data.model.CourseUpdatePromptVO;
import com.xjy.data.model.JobNameDemandCount;
import com.xjy.data.model.MatrixVO;
import com.xjy.data.model.MatrixVO.SkillRef;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.TagJobNameCount;
import com.xjy.data.model.TagPairCount;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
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
 * 技能-岗位关联服务：0-1 关联矩阵、三类关联洞察与高关联能力组合清单。
 * 矩阵系数=岗位记录中包含该技能的比例；组合关联度=Jaccard（共同岗位数÷并集岗位数）。
 * 能力层级：≥0.6 核心能力、≥0.3 进阶能力、其余专业能力；无数据维度显式"无数据"。
 * 统计口径经 StatsQueryPolicy（AD-09）：技能频次/共现按 LABELED_JOB，岗位需求按 EFFECTIVE_JOB。
 * Implements: spec.md#REQ-43、AC-44；plan.md#3.2 `/api/v1/analysis/skill-job-matrix`（v3.37.0）。
 */
@Service
public class SkillJobMatrixService {

    static final String DATA_SCOPE_LABEL = "去重有效职位数";
    static final int MATRIX_SKILL_LIMIT = 10;
    static final int MATRIX_JOB_LIMIT = 8;
    static final int COMBINATION_LIMIT = 10;
    static final int MAIN_JOB_LIMIT = 3;
    static final double CORE_THRESHOLD = 0.6;
    static final double ADVANCED_THRESHOLD = 0.3;
    static final double WEAK_COVERAGE_THRESHOLD = 0.1;
    static final String LEVEL_CORE = "核心能力";
    static final String LEVEL_ADVANCED = "进阶能力";
    static final String LEVEL_PROFESSIONAL = "专业能力";
    static final String NO_DATA = "无数据";
    static final String TYPE_STRONGEST = "最强技能组合";
    static final String TYPE_COURSE = "课程联动优化";
    static final String TYPE_WEAK = "弱关联提示";

    private final SkillRankingMapper skillRankingMapper;
    private final SkillTrendMapper skillTrendMapper;
    private final JobStructureMapper jobStructureMapper;
    private final SkillJobPairMapper skillJobPairMapper;
    private final CourseClient courseClient;

    public SkillJobMatrixService(SkillRankingMapper skillRankingMapper,
                                 SkillTrendMapper skillTrendMapper,
                                 JobStructureMapper jobStructureMapper,
                                 SkillJobPairMapper skillJobPairMapper,
                                 CourseClient courseClient) {
        this.skillRankingMapper = skillRankingMapper;
        this.skillTrendMapper = skillTrendMapper;
        this.jobStructureMapper = jobStructureMapper;
        this.skillJobPairMapper = skillJobPairMapper;
        this.courseClient = courseClient;
    }

    public MatrixVO matrix(DashboardFilter filter) {
        LocalDate start = filter.periodStart();
        LocalDate end = filter.periodEnd();
        StatsCriteria labeled = StatsCriteria.of(Scope.LABELED_JOB, start, end, filter);
        StatsCriteria effective = StatsCriteria.of(Scope.EFFECTIVE_JOB, start, end, filter);

        List<SkillRef> skills = topSkills(skillRankingMapper.listTagStats(labeled));
        List<JobNameDemandCount> allDemands = nullSafe(
            jobStructureMapper.listAllJobDemandCounts(effective));
        List<JobNameDemandCount> demands = topJobs(allDemands);
        long totalJobNames = allDemands.size();

        TagJobRows tagJobRows = tagJobRows(skillTrendMapper.listTagJobNames(effective));
        List<MatrixVO.MatrixRow> rows = matrixRows(skills, demands, tagJobRows);

        Set<Long> skillIds = new HashSet<>();
        skills.forEach(skill -> skillIds.add(skill.tagId()));
        List<PairMetric> pairs = pairMetrics(
            skillJobPairMapper.listTagPairs(effective), skillIds, tagJobRows, totalJobNames,
            demands);
        Map<Long, String> names = names(skills);

        return new MatrixVO(
            skills,
            demands.stream().map(JobNameDemandCount::getJobName).toList(),
            rows,
            insights(rows, demands, names, pairs),
            combinations(pairs, names),
            DATA_SCOPE_LABEL);
    }

    /** 矩阵行：当期频次 Top10 标准技能标签，按频次降序。 */
    private static List<SkillRef> topSkills(List<SkillTagStat> stats) {
        return nullSafe(stats).stream()
            .sorted(Comparator.comparingLong(SkillTagStat::getFrequency).reversed()
                .thenComparing(SkillTagStat::getTagName,
                    Comparator.nullsLast(Comparator.naturalOrder())))
            .limit(MATRIX_SKILL_LIMIT)
            .map(stat -> new SkillRef(stat.getTagId(), stat.getTagName()))
            .toList();
    }

    /** 矩阵列：需求量 Top8 岗位（SQL 已按需求量降序）。 */
    private static List<JobNameDemandCount> topJobs(List<JobNameDemandCount> rows) {
        return nullSafe(rows).stream()
            .filter(row -> row.getJobName() != null)
            .limit(MATRIX_JOB_LIMIT)
            .toList();
    }

    private static List<MatrixVO.MatrixRow> matrixRows(
        List<SkillRef> skills, List<JobNameDemandCount> demands, TagJobRows tagJobRows) {

        List<MatrixVO.MatrixRow> rows = new ArrayList<>(skills.size());
        for (SkillRef skill : skills) {
            Map<String, Long> counts = tagJobRows.counts()
                .getOrDefault(skill.tagId(), Map.of());
            List<Double> values = new ArrayList<>(demands.size());
            for (JobNameDemandCount demand : demands) {
                values.add(demand.getCount() <= 0 ? 0.0
                    : round2((double) counts.getOrDefault(demand.getJobName(), 0L)
                        / demand.getCount()));
            }
            rows.add(new MatrixVO.MatrixRow(skill.tagId(), skill.tagName(), values));
        }
        return rows;
    }

    /** 技能组合关联度：Jaccard=共同岗位数÷（技能 A 岗位数+技能 B 岗位数-共同岗位数）。 */
    private static List<PairMetric> pairMetrics(
        List<TagPairCount> rows, Set<Long> skillIds, TagJobRows tagJobRows,
        long totalJobNames, List<JobNameDemandCount> demands) {

        Map<String, Long> demandByName = new LinkedHashMap<>();
        for (JobNameDemandCount demand : demands) {
            demandByName.put(demand.getJobName(), demand.getCount());
        }
        List<PairMetric> metrics = new ArrayList<>();
        for (TagPairCount row : nullSafe(rows)) {
            if (!skillIds.contains(row.getTagId1()) || !skillIds.contains(row.getTagId2())) {
                continue;
            }
            long countA = tagJobRows.jobs().getOrDefault(row.getTagId1(), Set.of()).size();
            long countB = tagJobRows.jobs().getOrDefault(row.getTagId2(), Set.of()).size();
            long union = countA + countB - row.getJobCount();
            if (union <= 0) {
                continue;
            }
            Set<String> shared = new HashSet<>(
                tagJobRows.jobs().getOrDefault(row.getTagId1(), Set.of()));
            shared.retainAll(tagJobRows.jobs().getOrDefault(row.getTagId2(), Set.of()));
            List<String> mainJobs = shared.stream()
                .sorted(Comparator.comparingLong(
                        (String job) -> demandByName.getOrDefault(job, 0L)).reversed()
                    .thenComparing(Comparator.naturalOrder()))
                .limit(MAIN_JOB_LIMIT)
                .toList();
            metrics.add(new PairMetric(row.getTagId1(), row.getTagId2(), row.getJobCount(),
                round2((double) row.getJobCount() / union),
                totalJobNames <= 0 ? null
                    : round1(row.getJobCount() * 100.0 / totalJobNames),
                mainJobs));
        }
        metrics.sort(Comparator
            .comparingDouble(PairMetric::association).reversed()
            .thenComparing(Comparator.comparingLong(PairMetric::jobCount).reversed())
            .thenComparing(PairMetric::tagId1)
            .thenComparing(PairMetric::tagId2));
        return metrics;
    }

    private List<MatrixVO.AbilityCombination> combinations(
        List<PairMetric> pairs, Map<Long, String> names) {
        List<MatrixVO.AbilityCombination> combinations = new ArrayList<>();
        for (PairMetric pair : pairs.stream().limit(COMBINATION_LIMIT).toList()) {
            String level = level(pair.association());
            combinations.add(new MatrixVO.AbilityCombination(
                pair.tagId1(), pair.tagId2(),
                pairName(pair, names), pair.mainJobs(), pair.association(),
                pair.coveragePercent(), level, suggestion(level)));
        }
        return combinations;
    }

    /** 组合名称：技能标签名称 + 技能标签名称。 */
    private String pairName(PairMetric pair, Map<Long, String> names) {
        return names.getOrDefault(pair.tagId1(), String.valueOf(pair.tagId1()))
            + " + " + names.getOrDefault(pair.tagId2(), String.valueOf(pair.tagId2()));
    }

    private static Map<Long, String> names(List<SkillRef> skills) {
        Map<Long, String> names = new HashMap<>();
        for (SkillRef skill : skills) {
            names.put(skill.tagId(), skill.tagName());
        }
        return names;
    }

    private static String level(double association) {
        if (association >= CORE_THRESHOLD) {
            return LEVEL_CORE;
        }
        return association >= ADVANCED_THRESHOLD ? LEVEL_ADVANCED : LEVEL_PROFESSIONAL;
    }

    private static String suggestion(String level) {
        return switch (level) {
            case LEVEL_CORE -> "建议作为核心能力纳入课程体系，强化综合实训";
            case LEVEL_ADVANCED -> "建议作为进阶能力组合，配套专项课程与项目实践";
            default -> "建议作为专业能力补充，按岗位方向设置为选修";
        };
    }

    /** 三类关联洞察固定输出；无可用数据时内容显式"无数据"。 */
    private List<MatrixVO.Insight> insights(
        List<MatrixVO.MatrixRow> rows, List<JobNameDemandCount> demands,
        Map<Long, String> names, List<PairMetric> pairs) {

        List<MatrixVO.Insight> insights = new ArrayList<>(3);
        insights.add(strongestInsight(pairs, names));
        insights.add(courseInsight());
        insights.add(weakInsight(rows, demands));
        return insights;
    }

    private static MatrixVO.Insight strongestInsight(List<PairMetric> pairs,
                                                     Map<Long, String> names) {
        if (pairs.isEmpty()) {
            return new MatrixVO.Insight("PAIR-NONE", TYPE_STRONGEST, NO_DATA, NO_DATA);
        }
        PairMetric pair = pairs.get(0);
        String nameA = names.getOrDefault(pair.tagId1(), String.valueOf(pair.tagId1()));
        String nameB = names.getOrDefault(pair.tagId2(), String.valueOf(pair.tagId2()));
        String title = nameA + " + " + nameB;
        String content = String.format("两者在 %d 个岗位中共同出现，关联度 %.2f",
            pair.jobCount(), pair.association());
        return new MatrixVO.Insight(
            "PAIR-" + pair.tagId1() + "-" + pair.tagId2(), TYPE_STRONGEST, title, content);
    }

    /** 课程联动优化：取课程更新提示中"优先新增/建议增补"的技能；课程侧不可用显式说明。 */
    private MatrixVO.Insight courseInsight() {
        List<CourseUpdatePromptVO> prompts;
        try {
            prompts = courseClient.updatePrompts();
        } catch (RuntimeException ex) {
            return new MatrixVO.Insight("COURSE-UNAVAILABLE", TYPE_COURSE, NO_DATA,
                "课程侧数据不可用，暂无法生成课程联动优化");
        }
        if (prompts != null) {
            for (CourseUpdatePromptVO prompt : prompts) {
                if (prompt != null && prompt.skillName() != null
                    && ("优先新增".equals(prompt.courseCoverage())
                        || "建议增补".equals(prompt.courseCoverage()))) {
                    return new MatrixVO.Insight("COURSE-" + prompt.skillName(), TYPE_COURSE,
                        prompt.skillName(), prompt.suggestionText());
                }
            }
        }
        return new MatrixVO.Insight("COURSE-NONE", TYPE_COURSE, NO_DATA, NO_DATA);
    }

    /** 弱关联提示：在 Top 岗位中的最高关联系数低于 10% 的技能（按矩阵行顺序取首个）。 */
    private static MatrixVO.Insight weakInsight(List<MatrixVO.MatrixRow> rows,
                                                List<JobNameDemandCount> demands) {
        if (!rows.isEmpty() && !demands.isEmpty()) {
            for (MatrixVO.MatrixRow row : rows) {
                double max = row.values().stream().mapToDouble(Double::doubleValue)
                    .max().orElse(0.0);
                if (max < WEAK_COVERAGE_THRESHOLD) {
                    return new MatrixVO.Insight("WEAK-" + row.tagId(), TYPE_WEAK,
                        row.tagName(),
                        String.format("与 Top 岗位的最高关联系数为 %.2f，建议复核标签映射或岗位关联",
                            max));
                }
            }
        }
        return new MatrixVO.Insight("WEAK-NONE", TYPE_WEAK, NO_DATA, NO_DATA);
    }

    private static TagJobRows tagJobRows(List<TagJobNameCount> rows) {
        Map<Long, Map<String, Long>> counts = new HashMap<>();
        Map<Long, Set<String>> jobs = new HashMap<>();
        for (TagJobNameCount row : nullSafe(rows)) {
            counts.computeIfAbsent(row.getTagId(), key -> new HashMap<>())
                .merge(row.getJobName(), row.getCount(), Long::sum);
            jobs.computeIfAbsent(row.getTagId(), key -> new HashSet<>())
                .add(row.getJobName());
        }
        return new TagJobRows(counts, jobs);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static <T> List<T> nullSafe(List<T> rows) {
        return rows == null ? List.of() : rows;
    }

    private record TagJobRows(Map<Long, Map<String, Long>> counts,
                              Map<Long, Set<String>> jobs) {
    }

    private record PairMetric(Long tagId1, Long tagId2, long jobCount, double association,
                              Double coveragePercent, List<String> mainJobs) {
    }
}
