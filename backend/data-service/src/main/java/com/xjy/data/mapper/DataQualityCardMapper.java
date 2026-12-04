package com.xjy.data.mapper;

import com.xjy.data.model.RecentImportTaskVO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 数据覆盖与质量卡统计：导入渠道批次/记录数、手工补录按日聚合、最近导入与最近导入任务。
 * 数据来源仅有导入（REQ-36 v2.21）；质量评分分子/分母复用 DataQualityReportMapper。
 * Implements: spec.md#REQ-36、AC-38；plan.md#3.2 `/api/v1/dashboard/data-quality`。
 */
@Mapper
public interface DataQualityCardMapper {

    /** 人工导入批次数（上传产生的导入任务：无采集任务关联）。 */
    @Select("SELECT COUNT(*) FROM import_task WHERE collect_task_id IS NULL")
    long countManualImportBatches();

    @Select("SELECT COALESCE(SUM(total_records), 0) FROM import_task WHERE collect_task_id IS NULL")
    long sumManualImportRecords();

    /** 采集任务批次数（采集执行产生的导入任务）。 */
    @Select("SELECT COUNT(*) FROM import_task WHERE collect_task_id IS NOT NULL")
    long countCollectBatches();

    @Select("SELECT COALESCE(SUM(total_records), 0) FROM import_task WHERE collect_task_id IS NOT NULL")
    long sumCollectRecords();

    /** 手工补录批次按日聚合：同一天计 1 个批次（v2.22 裁决）。 */
    @Select("SELECT COUNT(DISTINCT DATE(collected_at)) FROM job_record FORCE INDEX (idx_jr_task)"
        + " WHERE task_id IS NULL AND collected_at IS NOT NULL")
    long countManualRecordBatches();

    @Select("SELECT COUNT(*) FROM job_record FORCE INDEX (idx_jr_task) WHERE task_id IS NULL")
    long countManualRecords();

    @Select("SELECT MAX(collected_at) FROM job_record")
    LocalDateTime findLatestCollectedAt();

    @Select("SELECT id, file_name AS fileName, status, created_at AS createdAt"
        + " FROM import_task ORDER BY created_at DESC LIMIT #{limit}")
    List<RecentImportTaskVO> findRecentImports(@Param("limit") int limit);
}
