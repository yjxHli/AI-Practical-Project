package com.xjy.data.mapper;

import com.xjy.data.model.JobFamilyMonthlyCount;
import com.xjy.data.stats.StatsCriteria;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 岗位需求趋势统计：按岗位族与月份聚合有效职位数（存量口径）。
 * 口径经 StatsQueryPolicy.where(scope)（AD-09）；筛选维度随条件进入 SQL。
 * Implements: spec.md#REQ-29、AC-35；plan.md#3.2 `/api/v1/dashboard/job-trend`。
 */
@Mapper
public interface JobTrendMapper {

    /** 期间内按岗位族 × 年月聚合的有效职位数（月视图取 13 个月、年视图取 4 年，用于对比上一期）。 */
    List<JobFamilyMonthlyCount> countEffectiveJobsByFamilyAndMonth(
        @Param("criteria") StatsCriteria criteria);
}
