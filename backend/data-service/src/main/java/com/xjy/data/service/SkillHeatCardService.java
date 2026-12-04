package com.xjy.data.service;

import com.xjy.data.mapper.SkillHeatMapper;
import com.xjy.data.model.MonthlyTagCount;
import com.xjy.data.model.SkillHeatCardVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.DashboardFilter.PeriodType;
import com.xjy.data.stats.ShortagePort;
import com.xjy.data.stats.StatsCriteria;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 技能标签热度卡服务：去重标签数、首次出现判定新增数、紧缺项数、按月去重标签数量柱图。
 * 时间归属=招聘需求发布时间；统计口径统一经 StatsQueryPolicy（AD-09）。
 * Implements: spec.md#REQ-14、AC-18、INV-06；plan.md#3.2。
 */
@Service
public class SkillHeatCardService {

    private final SkillHeatMapper skillHeatMapper;
    private final ShortagePort shortagePort;
    private final com.xjy.data.mapper.StatsMapper statsMapper;

    public SkillHeatCardService(SkillHeatMapper skillHeatMapper, ShortagePort shortagePort,
                                com.xjy.data.mapper.StatsMapper statsMapper) {
        this.skillHeatMapper = skillHeatMapper;
        this.shortagePort = shortagePort;
        this.statsMapper = statsMapper;
    }

    public SkillHeatCardVO skillHeat(DashboardFilter filter) {
        LocalDate start = filter.periodStart();
        LocalDate end = filter.periodEnd();
        StatsCriteria criteria = StatsCriteria.of(Scope.LABELED_JOB, start, end, filter);

        long distinctTags = skillHeatMapper.countDistinctTags(criteria);
        boolean labelingInProgress = statsMapper.countUnlabeledJobs(
            StatsCriteria.of(Scope.TOTAL, start, end, filter)) > 0;
        // 筛选范围无已打标岗位/标签时，紧缺数无统计意义，显式返回 null（前端显示“无法计算”）。
        Long shortage = distinctTags == 0 ? null : shortagePort.countShortage(filter);
        return new SkillHeatCardVO(
            distinctTags,
            skillHeatMapper.countNewTags(criteria),
            shortage,
            monthlyTrend(criteria, filter.periodType(), start),
            labelingInProgress);
    }

    /** 柱状图按月去重标签数量：季度 3 个点、年度 12 个点，缺失月份补 0。 */
    private List<SkillHeatCardVO.MonthlyTagPoint> monthlyTrend(
        StatsCriteria criteria, PeriodType periodType, LocalDate start) {

        Map<Integer, Long> countsByMonth = new HashMap<>();
        for (MonthlyTagCount row : skillHeatMapper.countDistinctTagsByMonth(criteria)) {
            countsByMonth.merge(row.getMonth(), row.getCount(), Long::sum);
        }

        int months = periodType == PeriodType.QUARTER ? 3 : 12;
        List<SkillHeatCardVO.MonthlyTagPoint> points = new ArrayList<>(months);
        for (int i = 0; i < months; i++) {
            LocalDate month = start.plusMonths(i);
            points.add(new SkillHeatCardVO.MonthlyTagPoint(
                String.format("%04d-%02d", month.getYear(), month.getMonthValue()),
                countsByMonth.getOrDefault(month.getMonthValue(), 0L)));
        }
        return points;
    }
}
