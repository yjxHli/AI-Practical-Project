package com.xjy.data.stats;

import com.xjy.data.mapper.AiCollabMapper;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.model.AiCollabTypeCount;
import com.xjy.data.model.AiCollabVO;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * AI 协同岗位结构卡服务：占比=协同岗位数÷当期软件相关岗位数（四个岗位族全部有效职位）。
 * 固定 2 子类（AI 应用开发 / AI 辅助测试·运维），图例占比之和=总占比；同比提升=PP。
 * Implements: spec.md#REQ-30、AC-72、INV-04；plan.md#3.2、#1.2 GAP-03。
 */
@Service
public class AiCollabService {

    static final String AI_APP_DEV = "AI_APP_DEV";
    static final String AI_TEST_OPS = "AI_TEST_OPS";

    private static final Map<String, String> SUBTYPE_LABELS = Map.of(
        AI_APP_DEV, "AI 应用开发",
        AI_TEST_OPS, "AI 辅助测试·运维");
    private static final String DATA_SCOPE_LABEL = "去重有效职位数";

    private final StatsMapper statsMapper;
    private final AiCollabMapper aiCollabMapper;

    public AiCollabService(StatsMapper statsMapper, AiCollabMapper aiCollabMapper) {
        this.statsMapper = statsMapper;
        this.aiCollabMapper = aiCollabMapper;
    }

    public AiCollabVO aiCollab(DashboardFilter filter) {
        LocalDate start = filter.periodStart();
        LocalDate end = filter.periodEnd();
        LocalDate previousStart = start.minusYears(1);
        LocalDate previousEnd = end.minusYears(1);

        boolean labelingInProgress = statsMapper.countUnlabeledJobs(
            StatsCriteria.of(Scope.TOTAL, start, end, filter)) > 0;
        long softwareJobs = statsMapper.countJobs(
            StatsCriteria.of(Scope.EFFECTIVE_JOB, start, end, filter));
        Map<String, Long> current = counts(aiCollabMapper.countByCollabType(
            StatsCriteria.of(Scope.AI_COLLAB, start, end, filter)));

        long previousSoftwareJobs = statsMapper.countJobs(
            StatsCriteria.of(Scope.EFFECTIVE_JOB, previousStart, previousEnd, filter));
        Map<String, Long> previous = counts(aiCollabMapper.countByCollabType(
            StatsCriteria.of(Scope.AI_COLLAB, previousStart, previousEnd, filter)));

        Double appRatio = ratio(current.getOrDefault(AI_APP_DEV, 0L), softwareJobs);
        Double opsRatio = ratio(current.getOrDefault(AI_TEST_OPS, 0L), softwareJobs);
        Double totalRatio = sum(appRatio, opsRatio);

        Double previousAppRatio = ratio(previous.getOrDefault(AI_APP_DEV, 0L), previousSoftwareJobs);
        Double previousOpsRatio = ratio(previous.getOrDefault(AI_TEST_OPS, 0L), previousSoftwareJobs);
        Double previousTotalRatio = sum(previousAppRatio, previousOpsRatio);

        AiCollabVO.PpChange yoyPp = totalRatio == null || previousTotalRatio == null
            ? new AiCollabVO.PpChange(false, null)
            : new AiCollabVO.PpChange(true, round(totalRatio - previousTotalRatio));

        List<AiCollabVO.SubtypeRatio> subtypes = List.of(
            new AiCollabVO.SubtypeRatio(AI_APP_DEV, SUBTYPE_LABELS.get(AI_APP_DEV), appRatio),
            new AiCollabVO.SubtypeRatio(AI_TEST_OPS, SUBTYPE_LABELS.get(AI_TEST_OPS), opsRatio));

        return new AiCollabVO(totalRatio, subtypes, yoyPp, DATA_SCOPE_LABEL, labelingInProgress);
    }

    /** 子类占比分母缺失（当期无软件相关岗位）时返回 null，不以 0% 冒充（AC-17/UH-06）。 */
    private static Double ratio(long part, long total) {
        if (total <= 0) {
            return null;
        }
        return round(part * 100.0 / total);
    }

    /** 子类占比之和=总占比：先各自 1 位小数，再求和，避免四舍五入后图例与中心不一致。 */
    private static Double sum(Double first, Double second) {
        if (first == null || second == null) {
            return null;
        }
        return round(first + second);
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static Map<String, Long> counts(List<AiCollabTypeCount> rows) {
        Map<String, Long> counts = new HashMap<>();
        if (rows == null) {
            return counts;
        }
        for (AiCollabTypeCount row : rows) {
            counts.merge(row.getAiCollabType(), row.getCount(), Long::sum);
        }
        return counts;
    }
}
