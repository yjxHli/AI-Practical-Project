package com.xjy.data.service;

import com.xjy.data.client.AiClient;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.model.AiInsightVO;
import com.xjy.data.model.ImportAnalysisAiResult;
import com.xjy.data.model.OverviewAiRequest;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.TagFirstSeen;
import com.xjy.data.model.TagFrequencyCount;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.data.stats.StatsCriteria;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 看板/分析页 AI 洞察：按当前筛选周期汇总热门技能、新增技能与热度变化，调用 ai-service 生成摘要与预警。
 * 数量类指标（技能总数/新增技能/热度指数）以库内统计为准；模型不可用时显式标记 UNAVAILABLE，
 * 并回退为按同比增速排序的新兴技能，保证页面仍可读（INV-07，不静默失败）。
 * Implements: spec.md#REQ-32、REQ-42；plan.md#3.2 `/api/v1/analysis/ai-insight`。
 */
@Service
public class AiInsightService {

    private static final Logger log = LoggerFactory.getLogger(AiInsightService.class);

    static final int TOP_SKILL_LIMIT = 6;
    static final int CHANGE_LIMIT = 4;
    static final double HIGH_WARNING_GROWTH = 20.0;
    static final String STATUS_OK = "OK";
    static final String STATUS_UNAVAILABLE = "UNAVAILABLE";
    static final String WARNING_HIGH = "高预警";
    static final String WARNING_MEDIUM = "中预警";
    private static final int MESSAGE_MAX_LENGTH = 300;

    private final SkillRankingMapper skillRankingMapper;
    private final SkillHeatCalculator skillHeatCalculator;
    private final DashboardService dashboardService;
    private final AiClient aiClient;

    public AiInsightService(SkillRankingMapper skillRankingMapper,
                            SkillHeatCalculator skillHeatCalculator,
                            DashboardService dashboardService, AiClient aiClient) {
        this.skillRankingMapper = skillRankingMapper;
        this.skillHeatCalculator = skillHeatCalculator;
        this.dashboardService = dashboardService;
        this.aiClient = aiClient;
    }

    public AiInsightVO insight(DashboardFilter filter) {
        LocalDate start = filter.periodStart();
        LocalDate end = filter.periodEnd();
        StatsCriteria current = StatsCriteria.of(Scope.LABELED_JOB, start, end, filter);
        StatsCriteria previous = StatsCriteria.of(
                Scope.LABELED_JOB, start.minusYears(1), end.minusYears(1), filter);

        List<SkillTagStat> stats = nullSafe(skillRankingMapper.listTagStats(current));
        Map<Long, Long> previousFrequency = new HashMap<>();
        for (TagFrequencyCount row : nullSafe(skillRankingMapper.listTagFrequency(previous))) {
            previousFrequency.merge(row.getTagId(), row.getFrequency(), Long::sum);
        }
        Map<Long, LocalDate> firstSeenDates = new HashMap<>();
        for (TagFirstSeen row : nullSafe(skillRankingMapper.listFirstSeenDates(current))) {
            firstSeenDates.put(row.getTagId(), row.getFirstDate());
        }
        Double overallAvgSalary = skillRankingMapper.averageSalary(current);
        long maxFrequency = stats.stream().mapToLong(SkillTagStat::getFrequency).max().orElse(0L);

        List<Candidate> candidates = new ArrayList<>(stats.size());
        long newSkillCount = 0;
        for (SkillTagStat stat : stats) {
            SkillHeatCalculator.Heat heat = skillHeatCalculator.compute(
                    stat.getFrequency(), previousFrequency.getOrDefault(stat.getTagId(), 0L),
                    stat.getAvgSalary(), maxFrequency, overallAvgSalary);
            boolean isNew = isNew(firstSeenDates.get(stat.getTagId()), start, end);
            if (isNew) {
                newSkillCount++;
            }
            candidates.add(new Candidate(stat.getTagId(), stat.getTagName(),
                    stat.getFrequency(), heat.heatIndex(), heat.yoy(), isNew));
        }
        candidates.sort(Comparator
                .comparingDouble(Candidate::heatIndex).reversed()
                .thenComparing(Comparator.comparingLong(Candidate::frequency).reversed())
                .thenComparing(Candidate::skillName,
                        Comparator.nullsLast(Comparator.naturalOrder())));

        List<OverviewAiRequest.SkillFrequency> topSkills = candidates.stream()
                .limit(TOP_SKILL_LIMIT)
                .map(candidate -> new OverviewAiRequest.SkillFrequency(
                        candidate.skillName(), candidate.frequency(), candidate.heatIndex(),
                        candidate.growthPct()))
                .toList();
        long totalJobs = dashboardService.jobDemand(filter).totalJobs();

        AiOutcome outcome = analyze(filter.periodValue(), totalJobs, candidates.size(),
                newSkillCount, topSkills, candidates);
        return new AiInsightVO(filter.periodValue(), outcome.status(), outcome.message(),
                outcome.summary(), totalJobs, candidates.size(), newSkillCount,
                outcome.emergingSkills(), outcome.confidencePct(),
                outcome.confidenceBenchmarkGapPp(), outcome.skillChanges());
    }

    private AiOutcome analyze(String periodLabel, long totalJobs, long skillTagTotal,
                              long newSkillCount,
                              List<OverviewAiRequest.SkillFrequency> topSkills,
                              List<Candidate> candidates) {
        try {
            ImportAnalysisAiResult result = aiClient.analyzeOverview(new OverviewAiRequest(
                    periodLabel, totalJobs, skillTagTotal, newSkillCount, topSkills));
            if (result == null) {
                return fallback(candidates, "AI 分析返回空结果");
            }
            Map<String, Candidate> byName = byName(candidates);
            Map<String, Double> aiGrowth = new HashMap<>();
            if (result.skillChanges() != null) {
                for (ImportAnalysisAiResult.SkillHeatChange change : result.skillChanges()) {
                    if (change != null && change.skillName() != null) {
                        aiGrowth.put(change.skillName(), change.growthPct());
                    }
                }
            }
            List<AiInsightVO.SkillChange> changes = new ArrayList<>();
            if (result.skillChanges() != null) {
                for (ImportAnalysisAiResult.SkillHeatChange change : result.skillChanges()) {
                    if (change == null || change.skillName() == null) {
                        continue;
                    }
                    Candidate candidate = byName.get(change.skillName());
                    changes.add(new AiInsightVO.SkillChange(change.skillName(),
                            growthOf(change.growthPct(), candidate),
                            candidate == null ? null : candidate.heatIndex()));
                    if (changes.size() >= CHANGE_LIMIT) {
                        break;
                    }
                }
            }
            if (changes.isEmpty()) {
                changes = fallbackChanges(candidates);
            }

            List<AiInsightVO.EmergingSkill> emerging = new ArrayList<>();
            if (result.emergingSkills() != null) {
                for (String name : result.emergingSkills()) {
                    if (name == null || name.isBlank()) {
                        continue;
                    }
                    String skillName = name.trim();
                    Candidate candidate = byName.get(skillName);
                    Double growth = growthOf(aiGrowth.get(skillName), candidate);
                    emerging.add(new AiInsightVO.EmergingSkill(skillName, growth,
                            warningLevel(growth), candidate == null ? null : candidate.heatIndex()));
                    if (emerging.size() >= CHANGE_LIMIT) {
                        break;
                    }
                }
            }
            if (emerging.isEmpty()) {
                emerging = fallbackEmerging(candidates);
            }
            return new AiOutcome(result.summary(), emerging, result.confidencePct(),
                    result.confidenceBenchmarkGapPp(), changes, STATUS_OK, null);
        } catch (RuntimeException ex) {
            log.warn("看板 AI 洞察调用失败 period={}", periodLabel, ex);
            return fallback(candidates, "AI 洞察暂不可用："
                    + (ex.getMessage() == null ? "未知错误" : ex.getMessage()));
        }
    }

    private static AiOutcome fallback(List<Candidate> candidates, String message) {
        return new AiOutcome(null, fallbackEmerging(candidates), null, null,
                fallbackChanges(candidates), STATUS_UNAVAILABLE, truncate(message));
    }

    /** 回退：同比增速最高的前 4 个上升技能。 */
    private static List<AiInsightVO.EmergingSkill> fallbackEmerging(List<Candidate> candidates) {
        return candidates.stream()
                .filter(candidate -> candidate.growthPct() != null && candidate.growthPct() > 0)
                .sorted(Comparator.comparingDouble(Candidate::growthPct).reversed())
                .limit(CHANGE_LIMIT)
                .map(candidate -> new AiInsightVO.EmergingSkill(candidate.skillName(),
                        candidate.growthPct(), warningLevel(candidate.growthPct()),
                        candidate.heatIndex()))
                .toList();
    }

    /** 回退：热度最高的前 4 个技能及其同比增速。 */
    private static List<AiInsightVO.SkillChange> fallbackChanges(List<Candidate> candidates) {
        return candidates.stream()
                .limit(CHANGE_LIMIT)
                .map(candidate -> new AiInsightVO.SkillChange(candidate.skillName(),
                        candidate.growthPct(), candidate.heatIndex()))
                .toList();
    }

    private static Double growthOf(Double aiGrowth, Candidate candidate) {
        if (aiGrowth != null) {
            return aiGrowth;
        }
        return candidate == null ? null : candidate.growthPct();
    }

    private static String warningLevel(Double growth) {
        if (growth != null && growth >= HIGH_WARNING_GROWTH) {
            return WARNING_HIGH;
        }
        return WARNING_MEDIUM;
    }

    private static Map<String, Candidate> byName(List<Candidate> candidates) {
        Map<String, Candidate> map = new LinkedHashMap<>();
        for (Candidate candidate : candidates) {
            if (candidate.skillName() != null) {
                map.putIfAbsent(candidate.skillName(), candidate);
            }
        }
        return map;
    }

    /** "新增"=首次出现日期落在所选周期内。 */
    private static boolean isNew(LocalDate firstDate, LocalDate start, LocalDate end) {
        return firstDate != null && !firstDate.isBefore(start) && !firstDate.isAfter(end);
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= MESSAGE_MAX_LENGTH
                ? message : message.substring(0, MESSAGE_MAX_LENGTH);
    }

    private static <T> List<T> nullSafe(List<T> rows) {
        return rows == null ? List.of() : rows;
    }

    private record Candidate(Long tagId, String skillName, long frequency, double heatIndex,
                             Double growthPct, boolean isNew) {
    }

    private record AiOutcome(String summary, List<AiInsightVO.EmergingSkill> emergingSkills,
                             Double confidencePct, Double confidenceBenchmarkGapPp,
                             List<AiInsightVO.SkillChange> skillChanges, String status,
                             String message) {
    }
}
