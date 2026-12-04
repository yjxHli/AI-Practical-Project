package com.xjy.data.mapper;

import com.xjy.data.model.JobNameDemandCount;
import com.xjy.data.model.JobNameSalary;
import com.xjy.data.model.QuarterJobSalary;
import com.xjy.data.stats.StatsCriteria;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 岗位需求结构统计：季度有效职位数与平均月薪、全部岗位需求量与平均月薪、技能关联岗位。
 * 口径经 StatsQueryPolicy.where(scope)（AD-09）；筛选维度随条件进入 SQL。
 * Implements: spec.md#REQ-41、AC-42；plan.md#3.2 `/api/v1/analysis/job-structure`（v3.35.0）。
 */
@Mapper
public interface JobStructureMapper {

    /** 按季度聚合的有效职位数与平均月薪（salary_std 非空平均）。 */
    List<QuarterJobSalary> listQuarterJobSalary(@Param("criteria") StatsCriteria criteria);

    /** 全部聚合岗位的需求量，按需求量降序（同量按岗位名称升序保证稳定）。 */
    List<JobNameDemandCount> listAllJobDemandCounts(@Param("criteria") StatsCriteria criteria);

    /** 全部聚合岗位的平均月薪（salary_std 非空平均，无薪资数据不返回该岗位行）。 */
    List<JobNameSalary> listJobAvgSalaries(@Param("criteria") StatsCriteria criteria);

    /** 指定标准技能标签关联的岗位名称（技能下钻，去重）。 */
    List<String> listJobNamesBySkill(@Param("criteria") StatsCriteria criteria,
                                     @Param("skillTagId") Long skillTagId);
}
