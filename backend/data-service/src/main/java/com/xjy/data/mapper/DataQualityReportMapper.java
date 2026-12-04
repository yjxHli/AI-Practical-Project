package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 数据质量报告统计口径：正式表记录总数与软件相关岗位数（质量评分分子/分母）。
 * Implements: spec.md#REQ-36、AC-38；plan.md#3.2 /api/v1/data/reports/data-quality。
 */
@Mapper
public interface DataQualityReportMapper {

    /** 去重后正式记录数（不含校验失败/废弃与重复标记，2026-12-04 用户裁决）。 */
    @Select("SELECT COUNT(*) FROM job_record WHERE discard_flag = 0 AND duplicate_flag = 0")
    long countFormalRecords();

    /** 软件相关岗位数=四个岗位族有效职位（去重 + 已打岗位族 + 打标完成，INV-02）。 */
    @Select("SELECT COUNT(*) FROM job_record WHERE discard_flag = 0 AND duplicate_flag = 0"
            + " AND labeling_status = 'COMPLETED' AND job_family IS NOT NULL")
    long countSoftwareJobs();
}
