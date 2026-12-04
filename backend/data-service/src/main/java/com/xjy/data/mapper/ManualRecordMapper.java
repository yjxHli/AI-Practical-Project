package com.xjy.data.mapper;

import com.xjy.data.model.JobRecordEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;

/**
 * 手工补录写入：无导入批次（task_id=NULL，H-17），落来源渠道/采集导入时间/原始链接溯源三要素。
 * Implements: spec.md#REQ-75、AC-93、AC-95；db-design.md#TABLE-16。
 */
@Mapper
public interface ManualRecordMapper {

    @Insert("INSERT INTO job_record (task_id, company_id, company_name, job_name, work_city, province,"
            + " industry_category, publish_date, salary_raw, job_text, education_requirement,"
            + " work_experience, age_requirement, language_requirement, job_type, major_requirement,"
            + " gender_requirement, recruitment_req, benefits, duplicate_flag,"
            + " source_channel, collected_at, source_url)"
            + " VALUES (NULL, #{companyId}, #{companyName}, #{jobName}, #{workCity}, #{province},"
            + " #{industryCategory}, #{publishDate}, #{salaryRaw}, #{jobText}, #{educationRequirement},"
            + " #{workExperience}, #{ageRequirement}, #{languageRequirement}, #{jobType},"
            + " #{majorRequirement}, #{genderRequirement}, #{recruitmentReq}, #{benefits}, #{duplicateFlag},"
            + " #{sourceChannel}, #{collectedAt}, #{sourceUrl})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertManualRecord(JobRecordEntity record);
}
