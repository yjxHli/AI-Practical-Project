package com.xjy.data.mapper;

import com.xjy.data.model.JobNameDemandCount;
import com.xjy.data.model.JobNameFamilyCount;
import com.xjy.data.model.JobNameSkillCount;
import com.xjy.data.stats.StatsCriteria;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 岗位需求明细统计：按岗位名称聚合需求量、上期同名岗位需求量（同比）、核心技能要求。
 * 口径经 StatsQueryPolicy.where(scope)（AD-09）；筛选维度随条件进入 SQL。
 * Implements: spec.md#REQ-35、AC-37；plan.md#3.2 `/api/v1/dashboard/job-details`。
 */
@Mapper
public interface JobDetailMapper {

    /** 筛选范围内按岗位名称去重数（分页总数）。 */
    long countJobNames(@Param("criteria") StatsCriteria criteria);

    /** 筛选范围内首次出现时间落在本期的岗位类别数（新增类别）。 */
    long countNewJobNames(@Param("criteria") StatsCriteria criteria);

    /** 按需求量降序分页的岗位聚合行（同量按岗位名称升序保证稳定）。 */
    List<JobNameDemandCount> listJobDemandCounts(@Param("criteria") StatsCriteria criteria,
                                                 @Param("offset") int offset,
                                                 @Param("limit") int limit);

    /** 筛选范围内全部岗位需求量（用于紧缺指数分位计算，不分页）。 */
    List<JobNameDemandCount> listAllJobDemandCounts(@Param("criteria") StatsCriteria criteria);

    /** 指定岗位名称的上期需求量（同比基数）。 */
    List<JobNameDemandCount> listJobDemandCountsByNames(
        @Param("criteria") StatsCriteria criteria, @Param("jobNames") List<String> jobNames);

    /** 指定岗位名称的岗位族分布（服务层取占比最高者作为展示岗位族）。 */
    List<JobNameFamilyCount> listJobFamilies(@Param("criteria") StatsCriteria criteria,
                                             @Param("jobNames") List<String> jobNames);

    /** 指定岗位名称的核心技能标签计数（服务层按岗位取 Top N）。 */
    List<JobNameSkillCount> listCoreSkills(@Param("criteria") StatsCriteria criteria,
                                           @Param("jobNames") List<String> jobNames);
}
