package com.xjy.data.mapper;

import com.xjy.data.model.JobRecordEntity;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 岗位记录（job_record）判重只读查询：仅与有效记录（duplicate_flag=0，INV-01 先到有效）比较。
 */
@Mapper
public interface JobRecordMapper {

    /** 按归一化公司名取候选记录，岗位名称/工作城市归一后由 Service 精确比较。 */
    @Select("SELECT company_name, job_name, work_city FROM job_record"
            + " WHERE duplicate_flag = 0 AND LOWER(TRIM(company_name)) = #{companyName}")
    @ConstructorArgs({
            @org.apache.ibatis.annotations.Arg(column = "company_name", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "job_name", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "work_city", javaType = String.class)
    })
    List<ExistingJobKey> findActiveKeysByCompany(@Param("companyName") String companyName);

    record ExistingJobKey(String companyName, String jobName, String workCity) {
    }

    /** 溯源核对：按记录主键读取来源渠道/采集导入时间/原始链接（AC-95，缺失为 NULL）。 */
    @Select("SELECT id, source_channel, collected_at, source_url FROM job_record WHERE id = #{id}")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "source_channel", javaType = String.class),
            @Arg(column = "collected_at", javaType = LocalDateTime.class),
            @Arg(column = "source_url", javaType = String.class)
    })
    TraceabilityRow findTraceability(@Param("id") long id);

    record TraceabilityRow(Long id, String sourceChannel, LocalDateTime collectedAt,
                           String sourceUrl) {
    }

    /** 历史月度岗位需求（有效职位口径：duplicate_flag=0 且已打岗位族），按区域/行业/岗位族筛选。 */
    @Select("<script>"
            + "SELECT DATE_FORMAT(publish_date, '%Y-%m') AS month, COUNT(*) AS demand"
            + " FROM job_record"
            + " WHERE duplicate_flag = 0 AND job_family IS NOT NULL AND publish_date IS NOT NULL"
            + "<if test='region != null'> AND work_city = #{region}</if>"
            + "<if test='industry != null'> AND industry_category = #{industry}</if>"
            + "<if test='jobFamily != null'> AND job_family = #{jobFamily}</if>"
            + " GROUP BY DATE_FORMAT(publish_date, '%Y-%m') ORDER BY month"
            + "</script>")
    @ConstructorArgs({
            @Arg(column = "month", javaType = String.class),
            @Arg(column = "demand", javaType = long.class)
    })
    List<MonthlyDemand> findMonthlyDemand(@Param("region") String region,
                                          @Param("industry") String industry,
                                          @Param("jobFamily") String jobFamily);

    record MonthlyDemand(String month, long demand) {
    }

    /** 数据质量管理：校验记录存在并读取重复标记现状（编辑/删除/重复标记维护前）。 */
    @Select("SELECT id, duplicate_flag, duplicate_of_id, company_name, job_name, work_city"
            + " FROM job_record WHERE id = #{id}")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "duplicate_flag", javaType = boolean.class),
            @Arg(column = "duplicate_of_id", javaType = Long.class),
            @Arg(column = "company_name", javaType = String.class),
            @Arg(column = "job_name", javaType = String.class),
            @Arg(column = "work_city", javaType = String.class)
    })
    QualityRow findQualityRow(@Param("id") long id);

    record QualityRow(Long id, boolean duplicateFlag, Long duplicateOfId, String companyName,
                      String jobName, String workCity) {
    }

    /** 编辑记录：只更新业务可编辑字段，不改溯源字段与 AI 标记（INV-04/AC-95）。 */
    @Update("UPDATE job_record SET company_name = #{companyName}, job_name = #{jobName},"
            + " work_city = #{workCity}, province = #{province},"
            + " industry_category = #{industryCategory}, publish_date = #{publishDate},"
            + " salary_raw = #{salaryRaw}, job_text = #{jobText},"
            + " education_requirement = #{educationRequirement},"
            + " work_experience = #{workExperience}, age_requirement = #{ageRequirement},"
            + " language_requirement = #{languageRequirement}, job_type = #{jobType},"
            + " major_requirement = #{majorRequirement},"
            + " gender_requirement = #{genderRequirement},"
            + " recruitment_req = #{recruitmentReq}, benefits = #{benefits}"
            + " WHERE id = #{id}")
    int updateEditableFields(JobRecordEntity record);

    /** 删除记录（正式表物理删除）。 */
    @Delete("DELETE FROM job_record WHERE id = #{id}")
    int deleteById(@Param("id") long id);

    /** 重新标记重复时查找同公司先到有效记录（duplicate_flag=0，排除自身），岗位名/城市由 Service 归一比较。 */
    @Select("SELECT id, company_name, job_name, work_city FROM job_record"
            + " WHERE duplicate_flag = 0 AND id <> #{excludeId}"
            + " AND LOWER(TRIM(company_name)) = #{companyName}")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "company_name", javaType = String.class),
            @Arg(column = "job_name", javaType = String.class),
            @Arg(column = "work_city", javaType = String.class)
    })
    List<ActiveCounterpart> findActiveCounterparts(@Param("companyName") String companyName,
                                                   @Param("excludeId") long excludeId);

    record ActiveCounterpart(Long id, String companyName, String jobName, String workCity) {
    }

    /** 维护重复标记：duplicate_flag=1 时 duplicate_of_id 必须非空（CK-05），取消时同时清空指向。 */
    @Update("UPDATE job_record SET duplicate_flag = #{duplicate},"
            + " duplicate_of_id = #{duplicateOfId} WHERE id = #{id}")
    int updateDuplicateFlag(@Param("id") long id, @Param("duplicate") boolean duplicate,
                            @Param("duplicateOfId") Long duplicateOfId);

    /** 岗位族人工校正：以人工结果为准（AC-13）；AI 回写使用 COALESCE 不覆盖校正值。 */
    @Update("UPDATE job_record SET job_family = #{jobFamily} WHERE id = #{id}")
    int updateJobFamily(@Param("id") long id, @Param("jobFamily") String jobFamily);
}
