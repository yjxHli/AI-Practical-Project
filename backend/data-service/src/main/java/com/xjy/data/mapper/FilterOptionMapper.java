package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 筛选枚举数据访问：从正式岗位记录读取去重后的城市与行业，供前端下拉使用。
 * 排除重复标记记录，避免字典出现无效值（INV-01）。
 * Implements: spec.md#REQ-12、REQ-39；plan.md#3.2 `/api/v1/dashboard/filter-options`。
 */
@Mapper
public interface FilterOptionMapper {

    @Select("SELECT DISTINCT work_city FROM job_record"
            + " WHERE duplicate_flag = 0 AND COALESCE(TRIM(work_city), '') <> ''"
            + " ORDER BY work_city")
    List<String> listRegions();

    @Select("SELECT DISTINCT industry_category FROM job_record"
            + " WHERE duplicate_flag = 0 AND COALESCE(TRIM(industry_category), '') <> ''"
            + " ORDER BY industry_category")
    List<String> listIndustries();
}
