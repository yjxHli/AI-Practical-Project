package com.xjy.data.service;

import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.model.DailyJobCount;
import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.model.LatestPeriodVO;
import com.xjy.data.stats.DashboardCache;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.StatsCalculator;
import com.xjy.data.stats.StatsCriteria;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 看板统计服务：岗位需求总量卡（去重口径、同比/环比、微趋势）。
 * 时间归属=招聘需求发布时间；统计口径统一经 StatsQueryPolicy（AD-09）。
 * Implements: spec.md#REQ-13、REQ-29、AC-14、AC-15、AC-16、AC-17、INV-06；plan.md#3.2。
 */
@Service
public class DashboardService {

    private static final String DATA_SCOPE_LABEL = "去重职位数";

    private final StatsMapper statsMapper;
    private final DashboardCache dashboardCache;

    public DashboardService(StatsMapper statsMapper, DashboardCache dashboardCache) {
        this.statsMapper = statsMapper;
        this.dashboardCache = dashboardCache;
    }

    public JobDemandCardVO jobDemand(DashboardFilter filter) {
        return dashboardCache.getOrLoad("job-demand", null, filter, JobDemandCardVO.class,
            () -> computeJobDemand(filter));
    }

    /** 最新有数据季度：页面首次进入时自动回退，无数据返回全 null。 */
    public LatestPeriodVO latestPeriod() {
        LocalDate latest = statsMapper.latestPublishDate();
        if (latest == null) {
            return new LatestPeriodVO(null, null, null);
        }
        int quarter = (latest.getMonthValue() - 1) / 3 + 1;
        return new LatestPeriodVO(latest, "QUARTER", latest.getYear() + "Q" + quarter);
    }

    private JobDemandCardVO computeJobDemand(DashboardFilter filter) {
        LocalDate start = filter.periodStart();
        LocalDate end = filter.periodEnd();

        long current = countJobs(filter, start, end);
        long samePeriodLastYear = countJobs(filter, start.minusYears(1), end.minusYears(1));

        // 环比口径：季度/近四个季度按窗口整体前移 3 个月，年度按前移 1 年（spec.md#REQ-39）。
        boolean yearly = filter.periodType() == PeriodType.YEAR;
        LocalDate previousStart = yearly ? start.minusYears(1) : start.minusMonths(3);
        LocalDate previousEnd = yearly ? end.minusYears(1) : end.minusMonths(3);
        long previous = countJobs(filter, previousStart, previousEnd);

        return new JobDemandCardVO(
            current,
            StatsCalculator.yoy(current, samePeriodLastYear),
            StatsCalculator.periodOverPeriod(current, previous),
            trend(filter, start, end),
            DATA_SCOPE_LABEL);
    }

    private long countJobs(DashboardFilter filter, LocalDate start, LocalDate end) {
        return statsMapper.countJobs(StatsCriteria.of(Scope.TOTAL, start, end, filter));
    }

    private List<JobDemandCardVO.TrendPoint> trend(
        DashboardFilter filter, LocalDate start, LocalDate end) {

        Map<LocalDate, Long> countsByDay = new HashMap<>();
        for (DailyJobCount row : statsMapper.countByPublishDate(
                StatsCriteria.of(Scope.TOTAL, start, end, filter))) {
            countsByDay.merge(row.getDay(), row.getCount(), Long::sum);
        }

        if (filter.periodType() == PeriodType.QUARTER) {
            List<JobDemandCardVO.TrendPoint> points = new ArrayList<>();
            for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
                points.add(new JobDemandCardVO.TrendPoint(
                    String.format("%02d-%02d", day.getMonthValue(), day.getDayOfMonth()),
                    countsByDay.getOrDefault(day, 0L)));
            }
            return points;
        }

        // 年度与近四个季度：按月 12 个点（近四个季度从窗口首月起算，跨年不合并同名月份）。
        YearMonth firstMonth = YearMonth.from(start);
        Map<YearMonth, Long> countsByMonth = new HashMap<>();
        countsByDay.forEach((day, count) ->
            countsByMonth.merge(YearMonth.from(day), count, Long::sum));
        List<JobDemandCardVO.TrendPoint> points = new ArrayList<>(12);
        for (int i = 0; i < 12; i++) {
            YearMonth month = firstMonth.plusMonths(i);
            points.add(new JobDemandCardVO.TrendPoint(
                String.format("%04d-%02d", month.getYear(), month.getMonthValue()),
                countsByMonth.getOrDefault(month, 0L)));
        }
        return points;
    }
}
