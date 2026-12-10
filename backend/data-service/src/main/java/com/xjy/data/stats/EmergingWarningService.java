package com.xjy.data.stats;

import com.xjy.data.client.CourseClient;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.model.EmergingWarningVO;
import com.xjy.data.model.SkillSnapshotVO;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.TagFrequencyCount;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 新兴技能预警：按所选周期技能需求同比增长率筛选高增长技能，并结合课程技能点覆盖情况给出预警等级。
 * 口径（2026-12-04 用户裁决）：增速≥20% 且未被课程覆盖=高预警；增速≥15% 且未覆盖=中预警；最多 4 条。
 * 课程侧不可用时覆盖率返回 null（界面显式提示“覆盖率不可用”），不伪造覆盖率。
 * Implements: spec.md#REQ-15；plan.md#3.2 `/api/v1/dashboard/emerging-warnings`。
 */
@Service
public class EmergingWarningService {

    static final double HIGH_GROWTH = 20.0;
    static final double MID_GROWTH = 15.0;
    static final int LIMIT = 4;

    private final SkillRankingMapper skillRankingMapper;
    private final CourseClient courseClient;

    public EmergingWarningService(SkillRankingMapper skillRankingMapper, CourseClient courseClient) {
        this.skillRankingMapper = skillRankingMapper;
        this.courseClient = courseClient;
    }

    public List<EmergingWarningVO> warnings(DashboardFilter filter) {
        LocalDate start = filter.periodStart();
        LocalDate end = filter.periodEnd();
        StatsCriteria current = StatsCriteria.of(Scope.LABELED_JOB, start, end, filter);
        StatsCriteria previous = StatsCriteria.of(
            Scope.LABELED_JOB, start.minusYears(1), end.minusYears(1), filter);

        List<SkillTagStat> stats = nullSafe(skillRankingMapper.listTagStats(current));
        Map<Long, Long> previousFrequency = frequencyMap(
            skillRankingMapper.listTagFrequency(previous));
        Set<Long> coveredTags = coveredTags();

        List<EmergingWarningVO> warnings = new ArrayList<>();
        for (SkillTagStat stat : stats) {
            long base = previousFrequency.getOrDefault(stat.getTagId(), 0L);
            if (base <= 0 || stat.getTagName() == null) {
                continue;
            }
            double growth = (stat.getFrequency() - base) * 100.0 / base;
            if (growth < MID_GROWTH) {
                continue;
            }
            Integer coverage = coveredTags == null
                ? null : (coveredTags.contains(stat.getTagId()) ? 100 : 0);
            warnings.add(new EmergingWarningVO(
                stat.getTagName(), round1(growth), coverage, level(growth, coverage)));
        }
        warnings.sort(Comparator.comparing(EmergingWarningVO::growthPercent,
            Comparator.nullsLast(Comparator.reverseOrder())));
        return warnings.stream().limit(LIMIT).toList();
    }

    private static String level(double growth, Integer coverage) {
        boolean uncovered = coverage == null || coverage < 50;
        return growth >= HIGH_GROWTH && uncovered ? "高预警" : "中预警";
    }

    /** 课程覆盖标签集合；课程侧不可用返回 null（显式降级，不伪造）。 */
    private Set<Long> coveredTags() {
        try {
            SkillSnapshotVO snapshot = courseClient.skillSnapshot();
            if (snapshot == null || snapshot.standardTagIds() == null) {
                return null;
            }
            return new HashSet<>(snapshot.standardTagIds());
        } catch (RuntimeException ex) {
            return null;
        }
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
}
