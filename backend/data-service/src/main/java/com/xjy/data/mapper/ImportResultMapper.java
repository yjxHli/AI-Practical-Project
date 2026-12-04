package com.xjy.data.mapper;

import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 导入结果面板只读查询（口径=本次导入批次，ASM-09）。
 * 统计口径：总记录=临时表全部行；有效=正式表 duplicate_flag=0；重复=正式表 duplicate_flag=1；
 * 缺失字段=临时表 FAIL 且原因为"缺失必填字段"（按记录计）。
 * Implements: spec.md#AC-80、INV-01/INV-09；plan.md#3.2 ImportResultVO。
 */
@Mapper
public interface ImportResultMapper {

    @Select("SELECT COUNT(*) FROM import_temp_record WHERE task_id = #{taskId}")
    long countBatchRecords(@Param("taskId") long taskId);

    @Select("SELECT COUNT(*) FROM job_record WHERE task_id = #{taskId} AND duplicate_flag = 0")
    long countValidRecords(@Param("taskId") long taskId);

    /** 计算机相关有效记录数（已归入四个岗位族），作为 AI 分析样本口径。 */
    @Select("SELECT COUNT(*) FROM job_record WHERE task_id = #{taskId} AND duplicate_flag = 0"
            + " AND job_family IS NOT NULL")
    long countEffectiveRecords(@Param("taskId") long taskId);

    @Select("SELECT COUNT(*) FROM job_record WHERE task_id = #{taskId} AND duplicate_flag = 1")
    long countDuplicateRecords(@Param("taskId") long taskId);

    @Select("SELECT COUNT(*) FROM import_temp_record WHERE task_id = #{taskId}"
            + " AND validation_status = 'FAIL' AND error_detail LIKE '缺失必填字段%'")
    long countMissingFieldRecords(@Param("taskId") long taskId);

    /** 必填 6 项（公司名称/岗位名称/工作城市/行业分类/技能要求/发布日期）齐全的入库记录数（完整率分子）。 */
    @Select("SELECT COUNT(*) FROM job_record WHERE task_id = #{taskId}"
            + " AND COALESCE(TRIM(company_name), '') <> ''"
            + " AND COALESCE(TRIM(job_name), '') <> ''"
            + " AND COALESCE(TRIM(work_city), '') <> ''"
            + " AND COALESCE(TRIM(industry_category), '') <> ''"
            + " AND COALESCE(TRIM(skill_requirement), '') <> ''"
            + " AND publish_date IS NOT NULL")
    long countRequiredFieldComplete(@Param("taskId") long taskId);

    /** 打标未完成记录数（任一 PENDING → 归一化完整度展示"标注进行中"，INV-09）。 */
    @Select("SELECT COUNT(*) FROM job_record WHERE task_id = #{taskId} AND labeling_status = 'PENDING'")
    long countPendingLabeling(@Param("taskId") long taskId);

    /** 已产出抽取标签的有效岗位数（归一化完整度分子）。 */
    @Select("SELECT COUNT(*) FROM job_record j WHERE j.task_id = #{taskId} AND j.duplicate_flag = 0"
            + " AND EXISTS (SELECT 1 FROM job_tag t WHERE t.job_id = j.id AND t.tag_source = 'EXTRACTED')")
    long countNormalizedJobs(@Param("taskId") long taskId);

    /** 异常薪资范围：月薪缺失或无法解析为数值/"数值-数值[K/千/万/元]"范围（REQ-06）。 */
    @Select("SELECT COUNT(*) FROM job_record WHERE task_id = #{taskId} AND duplicate_flag = 0"
            + " AND (salary_raw IS NULL OR TRIM(salary_raw) = ''"
            + "   OR (TRIM(salary_raw) NOT REGEXP '^[0-9]+(\\\\.[0-9]+)?$'"
            + "     AND TRIM(salary_raw) NOT REGEXP"
            + "       '^[0-9]+(\\\\.[0-9]+)?[-~][0-9]+(\\\\.[0-9]+)?[Kk千万元]?$'))")
    long countAbnormalSalary(@Param("taskId") long taskId);

    /** 岗位分页（有效记录）。 */
    @Select("SELECT id, job_name, work_city, salary_raw FROM job_record"
            + " WHERE task_id = #{taskId} AND duplicate_flag = 0"
            + " ORDER BY id LIMIT #{limit} OFFSET #{offset}")
    @ConstructorArgs({
            @org.apache.ibatis.annotations.Arg(column = "id", javaType = Long.class),
            @org.apache.ibatis.annotations.Arg(column = "job_name", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "work_city", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "salary_raw", javaType = String.class)
    })
    List<JobBriefRow> pageJobs(@Param("taskId") long taskId, @Param("limit") int limit,
                               @Param("offset") int offset);

    /** 本批次原始技能标签（IMPORTED，仅有效岗位）。 */
    @Select("SELECT t.job_id, t.tag_name FROM job_tag t"
            + " JOIN job_record j ON j.id = t.job_id"
            + " WHERE j.task_id = #{taskId} AND j.duplicate_flag = 0 AND t.tag_source = 'IMPORTED'"
            + " ORDER BY t.job_id, t.tag_name")
    @ConstructorArgs({
            @org.apache.ibatis.annotations.Arg(column = "job_id", javaType = Long.class),
            @org.apache.ibatis.annotations.Arg(column = "tag_name", javaType = String.class)
    })
    List<JobTagRow> listImportedTags(@Param("taskId") long taskId);

    record JobBriefRow(Long id, String jobName, String city, String salary) {
    }

    record JobTagRow(Long jobId, String tagName) {
    }

    /**
     * 本批次有效且已归入计算机相关岗位族（job_family 非空）的去重技能标签数。
     * 非计算机岗位不进入 AI 分析与技能标签统计（用户裁决 2026-12-03）。
     */
    @Select("SELECT COUNT(DISTINCT t.tag_name) FROM job_tag t"
            + " JOIN job_record j ON j.id = t.job_id"
            + " WHERE j.task_id = #{taskId} AND j.duplicate_flag = 0"
            + " AND j.job_family IS NOT NULL")
    long countDistinctTags(@Param("taskId") long taskId);

    /** 本批次计算机相关有效记录的去重岗位名称数（岗位标准化阶段摘要）。 */
    @Select("SELECT COUNT(DISTINCT j.job_name) FROM job_record j"
            + " WHERE j.task_id = #{taskId} AND j.duplicate_flag = 0"
            + " AND j.job_family IS NOT NULL")
    long countDistinctJobNames(@Param("taskId") long taskId);

    /** 本批次计算机相关有效记录中首次出现的技能标签数（历史其他任务/记录未出现，REQ-14 同口径）。 */
    @Select("SELECT COUNT(DISTINCT t.tag_name) FROM job_tag t"
            + " JOIN job_record j ON j.id = t.job_id"
            + " WHERE j.task_id = #{taskId} AND j.duplicate_flag = 0"
            + " AND j.job_family IS NOT NULL"
            + " AND NOT EXISTS (SELECT 1 FROM job_tag t2"
            + "   JOIN job_record j2 ON j2.id = t2.job_id"
            + "   WHERE t2.tag_name = t.tag_name"
            + "     AND (j2.task_id IS NULL OR j2.task_id <> j.task_id))")
    long countNewSkillTags(@Param("taskId") long taskId);

    /** 本批次首次出现的岗位族数（历史其他导入任务均未出现）。 */
    @Select("SELECT COUNT(*) FROM ("
            + " SELECT DISTINCT j.job_family FROM job_record j"
            + " WHERE j.task_id = #{taskId} AND j.duplicate_flag = 0"
            + " AND j.job_family IS NOT NULL AND j.job_family <> ''"
            + " AND NOT EXISTS (SELECT 1 FROM job_record o"
            + "   WHERE o.job_family = j.job_family AND o.task_id IS NOT NULL"
            + "   AND o.task_id <> j.task_id)"
            + ") t")
    long countNewJobFamilies(@Param("taskId") long taskId);

    /** 本批次技能频次 Top N（仅计算机相关有效岗位，按关联岗位去重计数）。 */
    @Select("SELECT t.tag_name, COUNT(DISTINCT t.job_id) AS recordCount FROM job_tag t"
            + " JOIN job_record j ON j.id = t.job_id"
            + " WHERE j.task_id = #{taskId} AND j.duplicate_flag = 0"
            + " AND j.job_family IS NOT NULL"
            + " GROUP BY t.tag_name ORDER BY recordCount DESC, t.tag_name ASC LIMIT #{limit}")
    @ConstructorArgs({
            @org.apache.ibatis.annotations.Arg(column = "tag_name", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "recordCount", javaType = Long.class)
    })
    List<TagFrequency> listTopTags(@Param("taskId") long taskId, @Param("limit") int limit);

    record TagFrequency(String tagName, Long recordCount) {
    }

    /**
     * 自动分析样本：仅本批次计算机相关有效记录（岗位族非空）的真实表格内容，
     * 供外部大模型据此产出岗位标准化、技能抽取、热度与趋势四阶段结论。
     */
    @Select("SELECT job_name, work_city, salary_raw, job_family,"
            + " COALESCE(skill_requirement, '') AS skill_requirement,"
            + " COALESCE(LEFT(job_text, 150), '') AS job_text"
            + " FROM job_record WHERE task_id = #{taskId} AND duplicate_flag = 0"
            + " AND job_family IS NOT NULL"
            + " ORDER BY id LIMIT #{limit}")
    @ConstructorArgs({
            @org.apache.ibatis.annotations.Arg(column = "job_name", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "work_city", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "salary_raw", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "job_family", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "skill_requirement", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "job_text", javaType = String.class)
    })
    List<AnalysisSample> listAnalysisSamples(@Param("taskId") long taskId,
                                             @Param("limit") int limit);

    record AnalysisSample(String jobName, String city, String salary, String jobFamily,
                          String skillRequirement, String jobText) {
    }
}
