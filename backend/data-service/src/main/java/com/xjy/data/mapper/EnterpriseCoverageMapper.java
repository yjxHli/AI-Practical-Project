package com.xjy.data.mapper;

import com.xjy.data.stats.StatsCriteria;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 数据覆盖企业统计：去重企业主体数、本期首次入库企业数、覆盖城市数。
 * 口径经 StatsQueryPolicy.where(scope)（AD-09）；筛选维度随条件进入 SQL。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2 `/api/v1/dashboard/enterprise-coverage`。
 */
@Mapper
public interface EnterpriseCoverageMapper {

    /** 时间范围内去重企业主体数（按公司名称去重，C-04 企业非筛选维度）。 */
    long countDistinctCompanies(@Param("criteria") StatsCriteria criteria);

    /** 本期首次入库企业数：按公司名称取最早入库时间，落在本期内才计新增。 */
    long countNewCompanies(@Param("criteria") StatsCriteria criteria);

    /** 时间范围内企业分布城市去重数。 */
    long countDistinctCities(@Param("criteria") StatsCriteria criteria);
}
