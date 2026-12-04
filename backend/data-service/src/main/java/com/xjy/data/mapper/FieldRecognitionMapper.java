package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 字段识别说明只读统计（口径：分母=正式表 job_record 全部记录，与 REQ-36 质量评分分母一致；
 * 识别质量与重复标记/打标状态无关，故不排除 duplicate_flag=1）。
 * Implements: spec.md#REQ-71、AC-82；plan.md#3.2 /imports/field-recognition。
 */
@Mapper
public interface FieldRecognitionMapper {

    @Select("SELECT COUNT(*) FROM job_record")
    long countFormalRecords();

    /** 岗位名称识别：正式表中岗位名称非空的记录数。 */
    @Select("SELECT COUNT(*) FROM job_record WHERE COALESCE(TRIM(job_name), '') <> ''")
    long countJobNameRecognized();

    /** 技能实体抽取：正式表中已产出 AI 抽取标签（tag_source=EXTRACTED）的记录数。 */
    @Select("SELECT COUNT(*) FROM job_record j WHERE EXISTS"
            + " (SELECT 1 FROM job_tag t WHERE t.job_id = j.id AND t.tag_source = 'EXTRACTED')")
    long countSkillExtracted();

    /** 城市标准化：正式表中工作地点与标准化省份均非空的记录数。 */
    @Select("SELECT COUNT(*) FROM job_record"
            + " WHERE COALESCE(TRIM(work_city), '') <> '' AND COALESCE(TRIM(province), '') <> ''")
    long countCityStandardized();
}
