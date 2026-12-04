package com.xjy.data.mapper;

import com.xjy.data.model.CityAvgSalary;
import com.xjy.data.model.CityJobCount;
import com.xjy.data.stats.StatsCriteria;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 区域岗位需求对比统计：按工作城市聚合周期内有效职位数（单位：个）。
 * 口径经 StatsQueryPolicy.where(scope)（AD-09）；筛选维度随条件进入 SQL。
 * Implements: spec.md#REQ-33、AC-97；plan.md#3.2 `/api/v1/dashboard/region-comparison`。
 */
@Mapper
public interface RegionCompareMapper {

    /** 按工作城市聚合的有效职位数，按岗位数降序（同数按城市名升序保证稳定）。 */
    List<CityJobCount> listCityJobCounts(@Param("criteria") StatsCriteria criteria);

    /** 按工作城市聚合的平均月薪（仅统计有薪资的有效职位），用于最高薪酬城市。 */
    List<CityAvgSalary> listCityAvgSalaries(@Param("criteria") StatsCriteria criteria);
}
