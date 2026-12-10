package com.xjy.data.stats;

import com.xjy.data.mapper.JobDetailMapper;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.mapper.TalentSupplyMapper;
import com.xjy.data.model.AiCollabVO;
import com.xjy.data.model.AnalysisKpiVO;
import com.xjy.data.model.EnterpriseCoverageVO;
import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.TagFrequencyCount;
import com.xjy.data.service.DashboardService;
import com.xjy.data.service.SkillHeatCalculator;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 分析页 4 KPI 聚合服务：直接复用看板卡片服务与统一口径（AD-09/ASM-10），不新造业务公式。
 * ①岗位需求总量复用 {@link DashboardService#jobDemand}；③AI 协同结构复用 {@link AiCollabService}；
 * ④数据覆盖企业复用 {@link EnterpriseCoverageService}；②技能标签热度用 {@link SkillRankingMapper}
 * 全量标签 + {@link SkillHeatCalculator}（C-09 同口径）计算热度均值与升降标签数。
 * Implements: spec.md#REQ-39、AC-41；plan.md#3.2 `/api/v1/analysis/kpi`（v3.8）。
 */
@Service
public class AnalysisKpiService {

    static final String SAMPLE_NOTE =
        "有效样本=去重后岗位数（discard_flag=0 且 duplicate_flag=0），时间归属=招聘需求发布时间；"
            + "各卡片数据口径见数据口径标注";

    private final DashboardService dashboardService;
    private final AiCollabService aiCollabService;
    private final EnterpriseCoverageService enterpriseCoverageService;
    private final SkillRankingMapper skillRankingMapper;
    private final SkillHeatCalculator skillHeatCalculator;
    private final JobDetailMapper jobDetailMapper;
    private final StatsMapper statsMapper;
    private final ShortageService shortageService;
    private final TalentSupplyMapper talentSupplyMapper;

    public AnalysisKpiService(DashboardService dashboardService,
                              AiCollabService aiCollabService,
                              EnterpriseCoverageService enterpriseCoverageService,
                              SkillRankingMapper skillRankingMapper,
                              SkillHeatCalculator skillHeatCalculator,
                              JobDetailMapper jobDetailMapper,
                              StatsMapper statsMapper,
                              ShortageService shortageService,
                              TalentSupplyMapper talentSupplyMapper) {
        this.dashboardService = dashboardService;
        this.aiCollabService = aiCollabService;
        this.enterpriseCoverageService = enterpriseCoverageService;
        this.skillRankingMapper = skillRankingMapper;
        this.skillHeatCalculator = skillHeatCalculator;
        this.jobDetailMapper = jobDetailMapper;
        this.statsMapper = statsMapper;
        this.shortageService = shortageService;
        this.talentSupplyMapper = talentSupplyMapper;
    }

    public AnalysisKpiVO kpi(DashboardFilter filter) {
        JobDemandCardVO jobDemand = dashboardService.jobDemand(filter);
        AiCollabVO aiCollab = aiCollabService.aiCollab(filter);
        EnterpriseCoverageVO coverage = enterpriseCoverageService.coverage(filter);
        StatsCriteria current = StatsCriteria.of(Scope.EFFECTIVE_JOB,
            filter.periodStart(), filter.periodEnd(), filter);
        boolean labelingInProgress = statsMapper.countUnlabeledJobs(
            StatsCriteria.of(Scope.TOTAL, filter.periodStart(), filter.periodEnd(), filter)) > 0;
        AnalysisKpiVO.JobCategoryKpi jobCategory = new AnalysisKpiVO.JobCategoryKpi(
            jobDetailMapper.countJobNames(current),
            jobDetailMapper.countNewJobNames(current),
            labelingInProgress);
        return new AnalysisKpiVO(
            jobDemand,
            computeSkillHeat(filter),
            aiCollab,
            coverage,
            jobCategory,
            computeRecruitCycle(filter),
            computeCourseCoverage(filter, labelingInProgress),
            computeSupplyDemand(filter, jobDemand.totalJobs()),
            jobDemand.totalJobs(),
            SAMPLE_NOTE);
    }

    /** 人才供需比（演示口径）：岗位需求量 ÷ 周期内人才供给人数；供给缺失时显式不可计算。 */
    private AnalysisKpiVO.SupplyDemandKpi computeSupplyDemand(DashboardFilter filter, long demand) {
        long supply = talentSupplyMapper.sumSupply(filter.periodStart(), filter.periodEnd());
        if (demand <= 0) {
            return new AnalysisKpiVO.SupplyDemandKpi(false, null, 0, supply, "当前周期无岗位需求");
        }
        if (supply <= 0) {
            return new AnalysisKpiVO.SupplyDemandKpi(false, null, demand, 0, "暂无人才供给演示数据");
        }
        return new AnalysisKpiVO.SupplyDemandKpi(true, round1((double) demand / supply), demand, supply,
            "岗位需求 : 人才供给（演示数据）");
    }

    /** 平均招聘周期近似：发布日期 → 导入/采集时间的平均天数，无可用样本返回 null。 */
    private AnalysisKpiVO.RecruitCycleKpi computeRecruitCycle(DashboardFilter filter) {
        StatsCriteria criteria = StatsCriteria.of(
            Scope.TOTAL, filter.periodStart(), filter.periodEnd(), filter);
        Double averageDays = statsMapper.averageRecruitDays(criteria);
        return new AnalysisKpiVO.RecruitCycleKpi(
            averageDays == null ? null : round1(averageDays));
    }

    /**
     * 课程技能覆盖率（替代原人才供需比）：命中课程技能点的已打标岗位 ÷ 已打标岗位。
     * 课程服务不可用时显式降级为 null + 原因，不阻断其他 KPI。
     */
    private AnalysisKpiVO.CourseCoverageKpi computeCourseCoverage(DashboardFilter filter,
                                                                 boolean labelingInProgress) {
        StatsCriteria criteria = StatsCriteria.of(
            Scope.LABELED_JOB, filter.periodStart(), filter.periodEnd(), filter);
        long labeled = statsMapper.countJobs(criteria);
        if (labeled == 0) {
            return new AnalysisKpiVO.CourseCoverageKpi(null, 0, 0,
                    labelingInProgress ? "标注进行中" : "无已打标岗位", labelingInProgress);
        }
        Set<Long> courseTagIds;
        try {
            courseTagIds = shortageService.courseStandardTagIds();
        } catch (ApiException ex) {
            return new AnalysisKpiVO.CourseCoverageKpi(null, 0, labeled,
                    "课程服务暂不可用", labelingInProgress);
        }
        if (courseTagIds.isEmpty()) {
            return new AnalysisKpiVO.CourseCoverageKpi(null, 0, labeled,
                    "课程未配置技能标签", labelingInProgress);
        }
        long covered = statsMapper.countJobsWithStdTags(criteria, List.copyOf(courseTagIds));
        return new AnalysisKpiVO.CourseCoverageKpi(
            round1(covered * 100.0 / labeled), covered, labeled, null, labelingInProgress);
    }

    /** 全量标签热度汇总：均值=各标签热度算术平均（1 位小数），升降按同比正负计数。 */
    private AnalysisKpiVO.SkillHeatKpi computeSkillHeat(DashboardFilter filter) {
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

        long maxFrequency = stats.stream().mapToLong(SkillTagStat::getFrequency).max().orElse(0L);
        long rising = 0;
        long falling = 0;
        double heatSum = 0.0;
        for (SkillTagStat stat : stats) {
            long previousFreq = previousFrequency.getOrDefault(stat.getTagId(), 0L);
            SkillHeatCalculator.Heat heat = skillHeatCalculator.compute(
                stat.getFrequency(), previousFreq, stat.getAvgSalary(), maxFrequency,
                overallAverageSalary);
            heatSum += heat.heatIndex();
            if (heat.yoy() > 0) {
                rising++;
            } else if (heat.yoy() < 0) {
                falling++;
            }
        }
        Double avgHeatIndex = stats.isEmpty() ? null : round1(heatSum / stats.size());
        return new AnalysisKpiVO.SkillHeatKpi(avgHeatIndex, rising, falling, stats.size());
    }

    private static double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static <T> List<T> nullSafe(List<T> rows) {
        return rows == null ? List.of() : rows;
    }
}
