package com.xjy.data.stats;

import com.xjy.data.client.AiClient;
import com.xjy.data.mapper.JobTrendMapper;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.model.JobFamilyMonthlyCount;
import com.xjy.data.model.JobTrendVO;
import com.xjy.data.model.PredictYearsRequest;
import com.xjy.data.model.PredictYearsVO;
import com.xjy.data.stats.StatsCalculator.ChangeRate;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.trace.TraceContext;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import feign.FeignException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 岗位需求趋势：3 岗位族多折线（月度有效职位数存量），月视图近 12 月、年视图近 3 年。
 * 最新年份无数据时由 ai-service 推断并标注（predicted=true）；推断失败显式标注该年份不可用（UH-13）。
 * 悬浮=对比上一期新增岗位数与环比%；底部=各族当期总量+同比增速（无法计算显式标注）。
 * Implements: spec.md#REQ-29、AC-35、INV-06、INV-09；plan.md#3.2、#5.2 ③、#1.2 UH-13。
 */
@Service
public class JobTrendService {

    static final List<String> JOB_FAMILIES =
        List.of("SOFTWARE_RD", "DATA_AI", "TEST_OPS", "PRODUCT_DESIGN");
    static final int MONTH_POINTS = 12;
    static final int YEAR_POINTS = 3;
    static final String VIEW_MONTH = "month";
    static final String VIEW_YEAR = "year";

    private static final String DATA_SCOPE_LABEL = "去重有效职位数";
    private static final Logger log = LoggerFactory.getLogger(JobTrendService.class);

    private final JobTrendMapper jobTrendMapper;
    private final StatsMapper statsMapper;
    private final AiClient aiClient;

    public JobTrendService(
        JobTrendMapper jobTrendMapper, StatsMapper statsMapper, AiClient aiClient) {
        this.jobTrendMapper = jobTrendMapper;
        this.statsMapper = statsMapper;
        this.aiClient = aiClient;
    }

    public JobTrendVO jobTrend(DashboardFilter filter, String view) {
        String normalized = normalizeView(view);
        return VIEW_MONTH.equals(normalized) ? monthly(filter) : yearly(filter);
    }

    private static String normalizeView(String view) {
        String normalized = view == null ? "" : view.trim().toLowerCase(Locale.ROOT);
        if (!VIEW_MONTH.equals(normalized) && !VIEW_YEAR.equals(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "view 仅支持 month|year: " + view);
        }
        return normalized;
    }

    /** 月视图：以筛选周期末月为终点，近 12 个月按月；额外取上一个月用于悬浮环比。 */
    private JobTrendVO monthly(DashboardFilter filter) {
        YearMonth endMonth = YearMonth.from(filter.periodEnd());
        YearMonth startMonth = endMonth.minusMonths(MONTH_POINTS - 1L);
        StatsCriteria criteria = StatsCriteria.of(
            Scope.EFFECTIVE_JOB, startMonth.minusMonths(1).atDay(1), filter.periodEnd(), filter);
        Map<String, Map<YearMonth, Long>> counts = groupByMonth(
            jobTrendMapper.countEffectiveJobsByFamilyAndMonth(criteria));

        List<JobTrendVO.FamilySeries> series = new ArrayList<>(JOB_FAMILIES.size());
        for (String family : JOB_FAMILIES) {
            Map<YearMonth, Long> familyCounts = counts.getOrDefault(family, Map.of());
            List<JobTrendVO.TrendPoint> points = new ArrayList<>(MONTH_POINTS);
            for (int index = 0; index < MONTH_POINTS; index++) {
                YearMonth month = startMonth.plusMonths(index);
                long current = familyCounts.getOrDefault(month, 0L);
                Long previous = familyCounts.get(month.minusMonths(1));
                points.add(actualPoint(month.toString(), current, previous));
            }
            series.add(new JobTrendVO.FamilySeries(family, points));
        }
        return new JobTrendVO(VIEW_MONTH, series, summaries(filter), DATA_SCOPE_LABEL);
    }

    /** 年视图：以筛选周期末年为终点，近 3 年按年；末年为唯一预测年份。 */
    private JobTrendVO yearly(DashboardFilter filter) {
        int endYear = filter.periodEnd().getYear();
        int startYear = endYear - (YEAR_POINTS - 1);
        StatsCriteria criteria = StatsCriteria.of(
            Scope.EFFECTIVE_JOB,
            LocalDate.of(startYear - 1, 1, 1),
            LocalDate.of(endYear, 12, 31),
            filter);
        Map<String, Map<YearMonth, Long>> counts = groupByMonth(
            jobTrendMapper.countEffectiveJobsByFamilyAndMonth(criteria));

        boolean predictEndYear = shouldPredictEndYear(counts, startYear, endYear);

        List<JobTrendVO.FamilySeries> series = new ArrayList<>(JOB_FAMILIES.size());
        for (String family : JOB_FAMILIES) {
            Map<YearMonth, Long> familyCounts = counts.getOrDefault(family, Map.of());
            List<JobTrendVO.TrendPoint> points = new ArrayList<>(YEAR_POINTS);
            for (int index = 0; index < YEAR_POINTS; index++) {
                int year = startYear + index;
                long current = annualCount(familyCounts, year);
                Long previous = annualCount(familyCounts, year - 1);
                if (year == endYear && predictEndYear) {
                    points.add(predictedPoint(year, familyCounts, endYear - 1, previous));
                } else {
                    points.add(actualPoint(String.valueOf(year), current, previous));
                }
            }
            series.add(new JobTrendVO.FamilySeries(family, points));
        }
        return new JobTrendVO(VIEW_YEAR, series, summaries(filter), DATA_SCOPE_LABEL);
    }

    /** 末年无数据、且窗口内更早年份有数据时，末年才作为 AI 预测年份（避免历史空档被误预测）。 */
    private static boolean shouldPredictEndYear(
        Map<String, Map<YearMonth, Long>> counts, int startYear, int endYear) {

        boolean endYearHasData = false;
        boolean earlierYearsHaveData = false;
        for (Map<YearMonth, Long> familyCounts : counts.values()) {
            for (Map.Entry<YearMonth, Long> entry : familyCounts.entrySet()) {
                if (entry.getValue() == null || entry.getValue() == 0) {
                    continue;
                }
                int year = entry.getKey().getYear();
                if (year == endYear) {
                    endYearHasData = true;
                } else if (year >= startYear) {
                    earlierYearsHaveData = true;
                }
            }
        }
        return !endYearHasData && earlierYearsHaveData;
    }

    private JobTrendVO.TrendPoint predictedPoint(
        int year, Map<YearMonth, Long> familyCounts, int seriesYear, Long previous) {

        List<Double> monthlySeries = yearlySeries(familyCounts, seriesYear);
        PredictYearsVO prediction = null;
        if (!monthlySeries.isEmpty()) {
            try {
                prediction = aiClient.predictYears(new PredictYearsRequest(monthlySeries));
            } catch (FeignException ex) {
                log.error("AI 趋势预测年份推断失败 year={} traceId={}",
                    year, TraceContext.currentTraceId(), ex);
            }
        }
        if (prediction == null || !prediction.available() || prediction.value() == null) {
            return new JobTrendVO.TrendPoint(
                String.valueOf(year), null, null, ChangeRate.notComputable(), true, false);
        }

        long predicted = Math.round(prediction.value());
        Long newJobs = previous == null || previous == 0 ? null : predicted - previous;
        ChangeRate change = StatsCalculator.periodOverPeriod(predicted, previous);
        return new JobTrendVO.TrendPoint(
            String.valueOf(year), predicted, newJobs, change, true, true);
    }

    /** 预测输入：上一完整年份的 12 个月序列（缺失月补 0）；该年无数据时返回空（不调用 AI）。 */
    private static List<Double> yearlySeries(Map<YearMonth, Long> familyCounts, int year) {
        boolean hasAnyData = false;
        List<Double> series = new ArrayList<>(12);
        for (int month = 1; month <= 12; month++) {
            Long count = familyCounts.get(YearMonth.of(year, month));
            if (count != null && count > 0) {
                hasAnyData = true;
            }
            series.add(count == null ? 0.0 : count.doubleValue());
        }
        return hasAnyData ? series : List.of();
    }

    private static JobTrendVO.TrendPoint actualPoint(String label, long current, Long previous) {
        Long newJobs = previous == null || previous == 0 ? null : current - previous;
        ChangeRate change = StatsCalculator.periodOverPeriod(current, previous);
        return new JobTrendVO.TrendPoint(label, current, newJobs, change, false, true);
    }

    private List<JobTrendVO.FamilySummary> summaries(DashboardFilter filter) {
        StatsCriteria base = StatsCriteria.of(
            Scope.EFFECTIVE_JOB, filter.periodStart(), filter.periodEnd(), filter);
        LocalDate lastYearStart = filter.periodStart().minusYears(1);
        LocalDate lastYearEnd = filter.periodEnd().minusYears(1);

        List<JobTrendVO.FamilySummary> summaries = new ArrayList<>(JOB_FAMILIES.size());
        for (String family : JOB_FAMILIES) {
            long total = statsMapper.countJobs(withFamily(base, family));
            long samePeriodLastYear = statsMapper.countJobs(new StatsCriteria(
                Scope.EFFECTIVE_JOB, lastYearStart, lastYearEnd,
                base.region(), base.industry(), family));
            summaries.add(new JobTrendVO.FamilySummary(
                family, total, StatsCalculator.yoy(total, samePeriodLastYear)));
        }
        return summaries;
    }

    private static StatsCriteria withFamily(StatsCriteria base, String family) {
        return new StatsCriteria(
            base.scope(), base.start(), base.end(), base.region(), base.industry(), family);
    }

    private static long annualCount(Map<YearMonth, Long> familyCounts, int year) {
        long total = 0;
        for (int month = 1; month <= 12; month++) {
            total += familyCounts.getOrDefault(YearMonth.of(year, month), 0L);
        }
        return total;
    }

    private static Map<String, Map<YearMonth, Long>> groupByMonth(
        List<JobFamilyMonthlyCount> rows) {

        Map<String, Map<YearMonth, Long>> grouped = new HashMap<>();
        if (rows == null) {
            return grouped;
        }
        for (JobFamilyMonthlyCount row : rows) {
            if (!JOB_FAMILIES.contains(row.getJobFamily())) {
                continue;
            }
            grouped.computeIfAbsent(row.getJobFamily(), key -> new HashMap<>())
                .merge(YearMonth.of(row.getYear(), row.getMonth()), row.getCount(), Long::sum);
        }
        return grouped;
    }
}
