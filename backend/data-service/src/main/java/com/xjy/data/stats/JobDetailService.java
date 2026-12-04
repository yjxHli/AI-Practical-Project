package com.xjy.data.stats;

import com.xjy.data.mapper.JobDetailMapper;
import com.xjy.data.model.JobDetailVO;
import com.xjy.data.model.JobNameDemandCount;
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
 * 不展示紧缺指数与状态列（v2.20 裁决，不保留占位）。
 * Implements: spec.md#REQ-35、AC-37；plan.md#3.2 `/api/v1/dashboard/job-details`。
 */
@Service
public class JobDetailService {

    static final int DEFAULT_SIZE = 20;
    static final int MAX_SIZE = 100;
    static final int CORE_SKILL_LIMIT = 3;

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

        List<String> pageJobNames = rows.stream().map(JobNameDemandCount::getJobName).toList();
        StatsCriteria previous = StatsCriteria.of(
            Scope.EFFECTIVE_JOB, start.minusYears(1), end.minusYears(1), filter);
        Map<String, Long> previousCounts = new HashMap<>();
        for (JobNameDemandCount row : nullSafe(
            jobDetailMapper.listJobDemandCountsByNames(previous, pageJobNames))) {
            previousCounts.put(row.getJobName(), row.getCount());
        }
        Map<String, List<String>> coreSkills = coreSkills(pageJobNames, current);

        List<JobDetailVO> items = new ArrayList<>(rows.size());
        for (JobNameDemandCount row : rows) {
            items.add(new JobDetailVO(
                row.getJobName(),
                row.getCount(),
                StatsCalculator.yoy(row.getCount(), previousCounts.get(row.getJobName())),
                coreSkills.getOrDefault(row.getJobName(), List.of())));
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
