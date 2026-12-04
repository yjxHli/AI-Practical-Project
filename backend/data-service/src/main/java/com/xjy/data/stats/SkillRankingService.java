package com.xjy.data.stats;

import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.model.SkillRankingVO;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.TagFirstSeen;
import com.xjy.data.model.TagFrequencyCount;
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
 * 技能热度排行服务：综合得分=f(需求频次+薪资溢价+需求增速) 三项加权，满分 100，权重 Nacos 可配。
 * 与看板技能热度共用 {@link SkillHeatCalculator}（ASM-10/C-09），按得分降序取 Top N；
 * "新晋"=本期首次出现且入榜（首次出现日期落在本期内）。
 * Implements: spec.md#REQ-32、AC-96、C-09；plan.md#3.2 `/api/v1/dashboard/skill-ranking`。
 */
@Service
public class SkillRankingService {

    static final int DEFAULT_TOP_N = 10;
    static final int MAX_TOP_N = 100;

    private final SkillRankingMapper skillRankingMapper;
    private final SkillHeatCalculator skillHeatCalculator;

    public SkillRankingService(SkillRankingMapper skillRankingMapper,
                               SkillHeatCalculator skillHeatCalculator) {
        this.skillRankingMapper = skillRankingMapper;
        this.skillHeatCalculator = skillHeatCalculator;
    }

    public SkillRankingVO ranking(DashboardFilter filter, Integer topN) {
        int limit = normalizeTopN(topN);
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
        Double overallAverageSalary = skillRankingMapper.averageSalary(current);
        Map<Long, LocalDate> firstSeenDates = new HashMap<>();
        for (TagFirstSeen row : nullSafe(skillRankingMapper.listFirstSeenDates(current))) {
            firstSeenDates.put(row.getTagId(), row.getFirstDate());
        }

        long maxFrequency = stats.stream().mapToLong(SkillTagStat::getFrequency).max().orElse(0L);
        List<Candidate> candidates = new ArrayList<>(stats.size());
        for (SkillTagStat stat : stats) {
            long previousFreq = previousFrequency.getOrDefault(stat.getTagId(), 0L);
            SkillHeatCalculator.Heat heat = skillHeatCalculator.compute(
                stat.getFrequency(), previousFreq, stat.getAvgSalary(), maxFrequency,
                overallAverageSalary);
            candidates.add(new Candidate(stat, heat, isNew(firstSeenDates.get(stat.getTagId()),
                start, end)));
        }
        candidates.sort(Comparator
            .comparingDouble((Candidate candidate) -> candidate.heat().heatIndex()).reversed()
            .thenComparing(Comparator.comparingLong(
                (Candidate candidate) -> candidate.stat().getFrequency()).reversed())
            .thenComparing(candidate -> candidate.stat().getTagName(),
                Comparator.nullsLast(Comparator.naturalOrder())));

        List<SkillRankingVO.RankingItem> items = new ArrayList<>();
        for (int index = 0; index < Math.min(limit, candidates.size()); index++) {
            Candidate candidate = candidates.get(index);
            SkillTagStat stat = candidate.stat();
            items.add(new SkillRankingVO.RankingItem(
                index + 1, stat.getTagId(), stat.getTagName(), stat.getFrequency(),
                candidate.heat().yoy(), candidate.heat().heatIndex(), candidate.isNew()));
        }
        return new SkillRankingVO(items, limit, candidates.size());
    }

    /** "新晋"=首次出现日期落在本期（入榜由 Top N 截取保证）。 */
    private static boolean isNew(LocalDate firstDate, LocalDate start, LocalDate end) {
        return firstDate != null && !firstDate.isBefore(start) && !firstDate.isAfter(end);
    }

    private static int normalizeTopN(Integer topN) {
        if (topN == null) {
            return DEFAULT_TOP_N;
        }
        if (topN < 1 || topN > MAX_TOP_N) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                "topN 必须在 1~" + MAX_TOP_N + ": " + topN);
        }
        return topN;
    }

    private static <T> List<T> nullSafe(List<T> rows) {
        return rows == null ? List.of() : rows;
    }

    private record Candidate(SkillTagStat stat, SkillHeatCalculator.Heat heat, boolean isNew) {
    }
}
