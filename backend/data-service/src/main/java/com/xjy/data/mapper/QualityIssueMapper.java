package com.xjy.data.mapper;

import com.xjy.data.model.QualityIssueVO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 数据质量问题清单与概览查询。
 * Implements: spec.md#REQ-57、AC-59；plan.md#3.2 `/api/v1/quality/overview`、`/issues`。
 */
@Mapper
public interface QualityIssueMapper {

    String ISSUE_CONDITION = "discard_flag = 0 AND (duplicate_flag = 1"
            + " OR company_name = '' OR job_name = '' OR work_city = ''"
            + " OR industry_category IS NULL OR industry_category = ''"
            + " OR industry_category = '未匹配')";

    @Select("SELECT COUNT(*) FROM job_record WHERE " + ISSUE_CONDITION)
    long countPending();

    @Select("SELECT COUNT(*) FROM job_record WHERE discard_flag = 0 AND duplicate_flag = 1")
    long countDuplicate();

    @Select("SELECT COUNT(*) FROM job_record WHERE discard_flag = 0 AND duplicate_flag = 0"
            + " AND (company_name = '' OR job_name = '' OR work_city = ''"
            + " OR industry_category IS NULL OR industry_category = '')")
    long countMissing();

    @Select("SELECT COUNT(*) FROM job_record WHERE discard_flag = 0 AND duplicate_flag = 0"
            + " AND (industry_category IS NULL OR industry_category = ''"
            + " OR industry_category = '未匹配')")
    long countUnmatched();

    @Select("SELECT COUNT(*) FROM clean_rule")
    long countRules();

    @Select("SELECT COUNT(*) FROM clean_rule WHERE enabled = 1")
    long countEnabledRules();

    @Select("SELECT COUNT(*) FROM quality_process_log WHERE handled_at >= #{weekStart}")
    long countWeeklyHandled(@Param("weekStart") LocalDateTime weekStart);

    /** 问题清单：按重复 > 缺失 > 未匹配优先级标注，按发布日期倒序，最多 100 条。 */
    @Select("SELECT id, job_name AS jobName, company_name AS companyName,"
            + " source_channel AS sourceChannel, publish_date AS publishDate,"
            + " CASE WHEN duplicate_flag = 1 THEN 'DUPLICATE'"
            + " WHEN company_name = '' OR job_name = '' OR work_city = ''"
            + "   OR industry_category IS NULL OR industry_category = '' THEN 'MISSING'"
            + " ELSE 'UNMATCHED' END AS issueType"
            + " FROM job_record WHERE " + ISSUE_CONDITION
            + " ORDER BY publish_date DESC, id DESC LIMIT 100")
    List<QualityIssueVO> listIssues();
}
