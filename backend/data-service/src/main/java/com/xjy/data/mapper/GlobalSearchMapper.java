package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 全局检索索引的数据来源（MySQL 权威表全量读取）。
 * 仅用于 ES 只读索引刷新，不对外提供检索查询。
 * Implements: plan.md#3.78.0 AD-13 /api/v1/global/search；spec.md#REQ-40。
 */
@Mapper
public interface GlobalSearchMapper {

    @Select("SELECT job_name AS title, COUNT(*) AS jobCount FROM job_record"
            + " WHERE duplicate_flag = 0 AND discard_flag = 0"
            + " GROUP BY job_name")
    @ConstructorArgs({
            @Arg(column = "title", javaType = String.class),
            @Arg(column = "jobCount", javaType = long.class)
    })
    List<JobHit> listJobs();

    @Select("SELECT tag_name AS title, tag_type AS tagType, category FROM std_skill_tag"
            + " WHERE status = 'ACTIVE'")
    @ConstructorArgs({
            @Arg(column = "title", javaType = String.class),
            @Arg(column = "tagType", javaType = String.class),
            @Arg(column = "category", javaType = String.class)
    })
    List<SkillHit> listSkills();

    @Select("SELECT company_name AS title, industry FROM company")
    @ConstructorArgs({
            @Arg(column = "title", javaType = String.class),
            @Arg(column = "industry", javaType = String.class)
    })
    List<CompanyHit> listCompanies();

    record JobHit(String title, long jobCount) {
    }

    record SkillHit(String title, String tagType, String category) {
    }

    record CompanyHit(String title, String industry) {
    }
}
