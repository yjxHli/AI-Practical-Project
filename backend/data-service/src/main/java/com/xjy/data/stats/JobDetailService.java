package com.xjy.data.stats;

import com.xjy.data.mapper.JobDetailMapper;
import com.xjy.data.model.JobDetailVO;
import com.xjy.data.model.JobNameDemandCount;
import com.xjy.data.model.JobNameFamilyCount;
import com.xjy.data.model.JobNameSkillCount;
import com.xjy.data.model.PageVO;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 岗位需求明细服务：筛选范围内全部岗位（按岗位名称聚合）按需求量降序分页。
 * 同比=该岗位需求量同比增速（上年同期缺失显式"无法计算"）；核心技能要求取映射标准技能标签 Top 3。
 * 紧缺指数=需求量 min-max 分位×60% + 同比增速 min-max 分位×40%（无同比时仅用需求分位）；
 * 状态阈值：≥80 紧缺、60~79 关注、<60 平稳（2026-12-04 用户裁决恢复该列）。
 * Implements: spec.md#REQ-35、AC-37；plan.md#3.2 `/api/v1/dashboard/job-details`。
 */
@Service
public class JobDetailService {

    static final int DEFAULT_SIZE = 20;
    static final int MAX_SIZE = 100;
    static final int CORE_SKILL_LIMIT = 3;
    private static final Map<String, String> FAMILY_LABELS = Map.of(
        "SOFTWARE_RD", "软件研发",
        "DATA_AI", "数据与 AI",
        "TEST_OPS", "测试运维",
        "PRODUCT_DESIGN", "产品设计");

    private final JobDetailMapper jobDetailMapper;

    public JobDetailService(JobDetailMapper jobDetailMapper) {
        this.jobDetailMapper = jobDetailMapper;
    }

    public PageVO<JobDetailVO> jobDetails(DashboardFilter filter, int page, int size) {
        validatePaging(page, size);
        LocalDate start = filter.periodStart();
        LocalDate end = filter.periodEnd();
        StatsCriteria current = StatsCriteria.of(Scope.EFFECTIVE_JOB, start, end, filter);
        long total = jobDetailMapper.countJobNames(current);
        if (total == 0) {
            return new PageVO<>(List.of(), 0);
        }

        List<JobNameDemandCount> rows = nullSafe(jobDetailMapper.listJobDemandCounts(
            current, (page - 1) * size, size));
        if (rows.isEmpty()) {
            return new PageVO<>(List.of(), total);
        }

        List<JobNameDemandCount> allRows = nullSafe(jobDetailMapper.listAllJobDemandCounts(current));
        Map<String, Long> allCounts = countMap(allRows);
        StatsCriteria previous = StatsCriteria.of(
            Scope.EFFECTIVE_JOB, start.minusYears(1), end.minusYears(1), filter);
        Map<String, Long> previousCounts = countMap(
            nullSafe(jobDetailMapper.listJobDemandCountsByNames(previous, new ArrayList<>(allCounts.keySet()))));
        Map<String, Double> demandPercentiles = percentiles(allCounts);
        Map<String, Double> yoyPercentiles = yoyPercentiles(allCounts, previousCounts);

        List<String> pageJobNames = rows.stream().map(JobNameDemandCount::getJobName).toList();
        Map<String, List<String>> coreSkills = coreSkills(pageJobNames, current);
        Map<String, String> families = families(pageJobNames, current);

        List<JobDetailVO> items = new ArrayList<>(rows.size());
        for (JobNameDemandCount row : rows) {
            String name = row.getJobName();
            double index = shortageIndex(demandPercentiles.get(name), yoyPercentiles.get(name));
            items.add(new JobDetailVO(
                name,
                families.getOrDefault(name, "未归类"),
                row.getCount(),
                StatsCalculator.yoy(row.getCount(), previousCounts.get(name)),
                coreSkills.getOrDefault(name, List.of()),
                round1(index),
                shortageStatus(index)));
        }
        return new PageVO<>(items, total);
    }

    /** 核心技能要求：按查询返回的计数降序取前 3 个标准技能标签。 */
    private Map<String, List<String>> coreSkills(List<String> pageJobNames, StatsCriteria current) {
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        for (JobNameSkillCount row : nullSafe(
            jobDetailMapper.listCoreSkills(current, pageJobNames))) {
            List<String> skills = grouped.computeIfAbsent(row.getJobName(),
                key -> new ArrayList<>(CORE_SKILL_LIMIT));
            if (skills.size() < CORE_SKILL_LIMIT && !skills.contains(row.getSkillName())) {
                skills.add(row.getSkillName());
            }
        }
        return grouped;
    }

    /** 岗位族：同一岗位名称下占比最高的岗位族（查询已按 count DESC 排序，首次出现即最大）。 */
    private Map<String, String> families(List<String> pageJobNames, StatsCriteria current) {
        Map<String, String> families = new HashMap<>();
        for (JobNameFamilyCount row : nullSafe(
            jobDetailMapper.listJobFamilies(current, pageJobNames))) {
            families.putIfAbsent(row.getJobName(),
                FAMILY_LABELS.getOrDefault(row.getJobFamily(), row.getJobFamily()));
        }
        return families;
    }

    private static Map<String, Long> countMap(List<JobNameDemandCount> rows) {
        Map<String, Long> counts = new HashMap<>();
        for (JobNameDemandCount row : rows) {
            counts.put(row.getJobName(), row.getCount());
        }
        return counts;
    }

    /** 需求量 min-max 分位（0~100）；全部相等时统一 100。 */
    private static Map<String, Double> percentiles(Map<String, Long> values) {
        if (values.isEmpty()) {
            return Map.of();
        }
        long min = values.values().stream().mapToLong(Long::longValue).min().orElse(0);
        long max = values.values().stream().mapToLong(Long::longValue).max().orElse(0);
        Map<String, Double> result = new HashMap<>();
        // 无差异时取中性 50，避免全部岗位被误判为“紧缺”。
        values.forEach((name, value) ->
            result.put(name, max == min ? 50.0 : (value - min) * 100.0 / (max - min)));
        return result;
    }

    /** 同比增速 min-max 分位（0~100）；无上年基数或全部相等时返回空/100。 */
    private static Map<String, Double> yoyPercentiles(Map<String, Long> current,
                                                      Map<String, Long> previous) {
        Map<String, Double> rates = new HashMap<>();
        current.forEach((name, value) -> {
            long base = previous.getOrDefault(name, 0L);
            if (base > 0) {
                rates.put(name, (value - base) * 100.0 / base);
            }
        });
        if (rates.isEmpty()) {
            return Map.of();
        }
        double min = rates.values().stream().mapToDouble(Double::doubleValue).min().orElse(0);
        double max = rates.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
        Map<String, Double> result = new HashMap<>();
        rates.forEach((name, value) ->
            result.put(name, max == min ? 50.0 : (value - min) * 100.0 / (max - min)));
        return result;
    }

    private static double shortageIndex(Double demandPercentile, Double yoyPercentile) {
        double demand = demandPercentile == null ? 0 : demandPercentile;
        if (yoyPercentile == null) {
            return demand;
        }
        return demand * 0.6 + yoyPercentile * 0.4;
    }

    private static String shortageStatus(double index) {
        if (index >= 80) {
            return "紧缺";
        }
        return index >= 60 ? "关注" : "平稳";
    }

    private static Double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static void validatePaging(int page, int size) {
        if (page < 1) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "页码必须≥1: " + page);
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                "每页条数必须在 1~" + MAX_SIZE + ": " + size);
        }
    }

    private static <T> List<T> nullSafe(List<T> rows) {
        return rows == null ? List.of() : rows;
    }
}
