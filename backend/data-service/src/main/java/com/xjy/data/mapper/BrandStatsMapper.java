package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 登录页品牌统计 Mapper：全部按 INV-06 去重口径（duplicate_flag=0）实时计算，INV-01 重复标记不进统计。
 * Implements: spec.md#REQ-28、AC-33、INV-01/INV-06；db-design.md#TABLE-16/TABLE-19。
 */
@Mapper
public interface BrandStatsMapper {

    /**
     * 岗位需求总量=所有去重后的岗位数量（spec 术语表；OPEN-04 岗位与招聘记录 1:1）。
     */
    @Select("SELECT COUNT(*) FROM job_record WHERE duplicate_flag = 0")
    long countValidJobs();

    /**
     * 覆盖企业数：企业按公司名称去重（REQ-28），排除重复标记记录（INV-01）。
     */
    @Select("SELECT COUNT(DISTINCT company_name) FROM job_record WHERE duplicate_flag = 0")
    long countValidCompanies();

    /**
     * 覆盖城市数：工作城市去重，排除重复标记记录（INV-01）。
     */
    @Select("SELECT COUNT(DISTINCT work_city) FROM job_record WHERE duplicate_flag = 0")
    long countValidCities();

    /**
     * 技能标签数：去重后的岗位侧技能标签数量（REQ-14 口径），排除重复标记记录（INV-01）。
     */
    @Select("SELECT COUNT(DISTINCT jt.tag_name) FROM job_tag jt"
            + " JOIN job_record jr ON jt.job_id = jr.id WHERE jr.duplicate_flag = 0")
    long countDistinctSkillTags();
}
