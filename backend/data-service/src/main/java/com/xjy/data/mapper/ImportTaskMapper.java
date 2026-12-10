package com.xjy.data.mapper;

import com.xjy.data.model.ImportTaskEntity;
import com.xjy.data.model.ImportTempRecordEntity;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 导入任务持久化 Mapper（import_task / import_temp_record / company 只读行业匹配）。
 * Implements: db-design.md#TABLE-12、TABLE-13、TABLE-18；spec.md#REQ-03、REQ-04、AC-04。
 */
@Mapper
public interface ImportTaskMapper {

    /** 当日任务编码已用最大序号（无记录返回 0），用于生成 IMP-YYYYMMDD-NNN。 */
    @Select("SELECT COALESCE(MAX(CAST(SUBSTRING(task_code, 14, 3) AS UNSIGNED)), 0) FROM import_task"
            + " WHERE task_code LIKE CONCAT(#{prefix}, '%')")
    int maxDailySequence(@Param("prefix") String prefix);

    @Insert("INSERT INTO import_task (task_code, file_name, file_object_key, file_size_bytes,"
            + " source_channel, total_records, status, batch_status)"
            + " VALUES (#{taskCode}, #{fileName}, #{fileObjectKey}, #{fileSizeBytes},"
            + " #{sourceChannel}, #{totalRecords}, #{status}, #{batchStatus})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ImportTaskEntity task);

    @Insert("<script>"
            + "INSERT INTO import_temp_record (task_id, row_no, raw_payload_json, validation_status,"
            + " discard_flag, error_detail) VALUES "
            + "<foreach collection='records' item='r' separator=','>"
            + "(#{r.taskId}, #{r.rowNo}, #{r.rawPayloadJson}, #{r.validationStatus},"
            + " #{r.discardFlag}, #{r.errorDetail})"
            + "</foreach>"
            + "</script>")
    int insertTempRecords(@Param("records") List<ImportTempRecordEntity> records);

    /** 按公司名称只读匹配已有行业（不回写 company）。 */
    @Select("<script>"
            + "SELECT company_name, industry FROM company WHERE company_name IN "
            + "<foreach collection='names' item='n' open='(' separator=',' close=')'>#{n}</foreach>"
            + "</script>")
    @ConstructorArgs({
            @Arg(column = "company_name", javaType = String.class),
            @Arg(column = "industry", javaType = String.class)
    })
    List<CompanyIndustry> findIndustries(@Param("names") List<String> names);

    /** 企业已有行业（只读）。 */
    record CompanyIndustry(String companyName, String industry) {
    }

    /** 待处理任务（超时清理扫描；FOR UPDATE 防止与人工确认并发，须在事务内调用）。 */
    @Select("SELECT id, task_code, file_object_key, created_at, status FROM import_task"
            + " WHERE status = 'PENDING'"
            + " AND (batch_status IS NULL OR batch_status NOT IN ('PENDING', 'RUNNING'))"
            + " FOR UPDATE")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "task_code", javaType = String.class),
            @Arg(column = "file_object_key", javaType = String.class),
            @Arg(column = "created_at", javaType = LocalDateTime.class),
            @Arg(column = "status", javaType = String.class)
    })
    List<PendingTask> findPendingTasks();

    @Delete("DELETE FROM import_temp_record WHERE task_id = #{taskId}")
    int deleteTempRecords(@Param("taskId") long taskId);

    @Delete("DELETE FROM import_task WHERE id = #{taskId}")
    int deleteTask(@Param("taskId") long taskId);

    record PendingTask(Long id, String taskCode, String fileObjectKey,
                       LocalDateTime createdAt, String status) {
    }

    /** 断点续跑游标：该任务已入库临时记录的最大文件行号（无记录为空）。 */
    @Select("SELECT MAX(row_no) FROM import_temp_record WHERE task_id = #{taskId}")
    Integer maxRowNo(@Param("taskId") long taskId);

    /** 批次进度：已处理记录数递增（任务状态保持待处理，供列表可见）。 */
    @Update("UPDATE import_task SET total_records = total_records + #{count} WHERE id = #{taskId}")
    int incrementTotalRecords(@Param("taskId") long taskId, @Param("count") int count);

    /** 系统级失败诊断（INV-07：不静默失败）。 */
    @Update("UPDATE import_task SET error_message = #{errorMessage} WHERE id = #{taskId}")
    int updateErrorMessage(@Param("taskId") long taskId, @Param("errorMessage") String errorMessage);

    /** 大文件分批状态（未启用分批返回 null）。 */
    @Select("SELECT batch_status FROM import_task WHERE id = #{id}")
    String findBatchStatus(@Param("id") long id);

    /** 待编排/可续跑的大文件任务（PENDING 首次处理，RUNNING 表示上次中断需续跑）。 */
    @Select("SELECT id, task_code, file_name, file_object_key, batch_status FROM import_task"
            + " WHERE batch_status IN ('PENDING', 'RUNNING') ORDER BY id LIMIT #{limit}")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "task_code", javaType = String.class),
            @Arg(column = "file_name", javaType = String.class),
            @Arg(column = "file_object_key", javaType = String.class),
            @Arg(column = "batch_status", javaType = String.class)
    })
    List<LargeFileTask> findPendingLargeTasks(@Param("limit") int limit);

    /** 抢占大文件任务：仅 PENDING/RUNNING 可迁移到 RUNNING，并发编排时只有一个执行。 */
    @Update("UPDATE import_task SET batch_status = 'RUNNING' WHERE id = #{taskId}"
            + " AND batch_status IN ('PENDING', 'RUNNING')")
    int claimLargeTask(@Param("taskId") long taskId);

    /** 落定分批结果：COMPLETED 或 FAILED（FAILED 保留诊断信息）。 */
    @Update("UPDATE import_task SET batch_status = #{status}, batch_message = #{message}"
            + " WHERE id = #{taskId}")
    int updateBatchStatus(@Param("taskId") long taskId, @Param("status") String status,
                          @Param("message") String message);

    record LargeFileTask(Long id, String taskCode, String fileName, String fileObjectKey,
                         String batchStatus) {
    }

    /** 任务摘要（映射视图/确认链路：任务编码 + 源文件定位 + 基础规模）。 */
    @Select("SELECT id, task_code, file_name, file_object_key, file_size_bytes, total_records, status"
            + " FROM import_task WHERE id = #{id}")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "task_code", javaType = String.class),
            @Arg(column = "file_name", javaType = String.class),
            @Arg(column = "file_object_key", javaType = String.class),
            @Arg(column = "file_size_bytes", javaType = Long.class),
            @Arg(column = "total_records", javaType = Integer.class),
            @Arg(column = "status", javaType = String.class)
    })
    TaskSummary findTaskById(@Param("id") long id);

    /** 溯源：任务来源渠道（人工导入/采集任务来源，写入 job_record.source_channel）。 */
    @Select("SELECT source_channel FROM import_task WHERE id = #{id}")
    String findSourceChannel(@Param("id") long id);

    /** 任务分析模型版本（未记录返回 null，不伪造；调用方需先校验任务存在）。 */
    @Select("SELECT model_version FROM import_task WHERE id = #{id}")
    String findModelVersion(@Param("id") long id);

    /** 回填实际执行 AI 分析的模型版本，供分析页与概览展示真实来源。 */
    @Update("UPDATE import_task SET model_version = #{modelVersion} WHERE id = #{taskId}")
    int updateModelVersion(@Param("taskId") long taskId,
                           @Param("modelVersion") String modelVersion);

    /** 已持久化的 AI 分析结果（任务未分析时各字段为 NULL）。 */
    @Select("SELECT ai_status, ai_message, ai_analysis_json FROM import_task WHERE id = #{taskId}")
    @ConstructorArgs({
            @Arg(column = "ai_status", javaType = String.class),
            @Arg(column = "ai_message", javaType = String.class),
            @Arg(column = "ai_analysis_json", javaType = String.class)
    })
    AnalysisResultRow findAiAnalysis(@Param("taskId") long taskId);

    /** 保存 AI 分析状态、提示与结构化结果，供页面刷新/切换任务后回显。 */
    @Update("UPDATE import_task SET ai_status = #{aiStatus}, ai_message = #{aiMessage},"
            + " ai_analysis_json = #{aiAnalysisJson} WHERE id = #{taskId}")
    int updateAiAnalysis(@Param("taskId") long taskId, @Param("aiStatus") String aiStatus,
                         @Param("aiMessage") String aiMessage,
                         @Param("aiAnalysisJson") String aiAnalysisJson);

    /** 仅更新 AI 分析状态（异常兜底复位，保留已保存的分析结果）。 */
    @Update("UPDATE import_task SET ai_status = #{aiStatus} WHERE id = #{taskId}")
    int updateAiStatus(@Param("taskId") long taskId, @Param("aiStatus") String aiStatus);

    /**
     * 抢占 AI 分析执行权：同一任务同时只允许一个分析请求调用模型；
     * 已完成/未分析/失败可重新分析，卡在 RUNNING 超过 10 分钟视为异常中断可再次抢占。
     */
    @Update("UPDATE import_task SET ai_status = 'RUNNING', ai_message = NULL WHERE id = #{taskId}"
            + " AND status = 'COMPLETED'"
            + " AND (ai_status IS NULL OR ai_status IN ('NOT_RUN', 'OK', 'UNAVAILABLE', 'FAILED')"
            + " OR (ai_status = 'RUNNING' AND updated_at < DATE_SUB(NOW(), INTERVAL 10 MINUTE)))")
    int claimAiAnalysis(@Param("taskId") long taskId);

    record AnalysisResultRow(String aiStatus, String aiMessage, String aiAnalysisJson) {
    }

    /** 人工确认完成：待处理 → 已处理，记录确认时间。 */
    @Update("UPDATE import_task SET status = #{status}, confirmed_at = #{confirmedAt} WHERE id = #{taskId}")
    int updateStatus(@Param("taskId") long taskId, @Param("status") String status,
                     @Param("confirmedAt") LocalDateTime confirmedAt);

    /** 打标回执成功：分析中 → 已完成（幂等：仅分析中任务迁移，重复回执不重复生效）。 */
    @Update("UPDATE import_task SET status = 'COMPLETED', error_message = NULL,"
            + " analyzed_at = #{now}, finished_at = #{now}"
            + " WHERE task_code = #{taskCode} AND status = 'ANALYZING'")
    int markTaggingCompleted(@Param("taskCode") String taskCode,
                             @Param("now") LocalDateTime now);

    /** 打标回执失败：分析中 → 失败，保留诊断信息（INV-07 显式失败，可重试）。 */
    @Update("UPDATE import_task SET status = 'FAILED', error_message = #{errorMessage},"
            + " finished_at = #{now} WHERE task_code = #{taskCode} AND status = 'ANALYZING'")
    int markTaggingFailed(@Param("taskCode") String taskCode,
                          @Param("errorMessage") String errorMessage,
                          @Param("now") LocalDateTime now);

    /** 企业行业回写（企业不存在时创建最小企业行；仅行业字段）。 */
    @Insert("INSERT INTO company (company_name, industry) VALUES (#{companyName}, #{industry})"
            + " ON DUPLICATE KEY UPDATE industry = VALUES(industry)")
    int upsertCompanyIndustry(@Param("companyName") String companyName,
                              @Param("industry") String industry);

    /** 文件未提供行业的企业名（仅有效临时记录）。 */
    @Select("SELECT DISTINCT JSON_UNQUOTE(JSON_EXTRACT(raw_payload_json, '$.companyName'))"
            + " FROM import_temp_record"
            + " WHERE task_id = #{taskId} AND discard_flag = 0"
            + " AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(raw_payload_json, '$.industry')), '') = ''")
    List<String> findCompanyNamesWithoutIndustry(@Param("taskId") long taskId);

    /** 校验入库：按行号升序分页读取临时记录（原始标准字段 JSON），保证大文件内存有界。 */
    @Select("SELECT row_no, raw_payload_json FROM import_temp_record"
            + " WHERE task_id = #{taskId} ORDER BY row_no LIMIT #{limit} OFFSET #{offset}")
    @ConstructorArgs({
            @Arg(column = "row_no", javaType = Integer.class),
            @Arg(column = "raw_payload_json", javaType = String.class)
    })
    List<TempRecordRow> listTempRecordPage(@Param("taskId") long taskId,
                                           @Param("offset") int offset,
                                           @Param("limit") int limit);

    /** 校验入库：回写行级校验结果（INV-08 仅行级标记废弃，不做任务级废弃）。 */
    @Update("UPDATE import_temp_record SET validation_status = #{status}, discard_flag = #{discardFlag},"
            + " error_detail = #{errorDetail} WHERE task_id = #{taskId} AND row_no = #{rowNo}")
    int updateTempRecordValidation(@Param("taskId") long taskId, @Param("rowNo") int rowNo,
                                   @Param("status") String status,
                                   @Param("discardFlag") boolean discardFlag,
                                   @Param("errorDetail") String errorDetail);

    /** 异常（废弃/校验不通过）记录抽样查看。 */
    @Select("SELECT row_no, validation_status, error_detail, raw_payload_json FROM import_temp_record"
            + " WHERE task_id = #{taskId} AND (discard_flag = 1 OR validation_status = 'FAIL')"
            + " ORDER BY row_no LIMIT #{limit}")
    @ConstructorArgs({
            @Arg(column = "row_no", javaType = Integer.class),
            @Arg(column = "validation_status", javaType = String.class),
            @Arg(column = "error_detail", javaType = String.class),
            @Arg(column = "raw_payload_json", javaType = String.class)
    })
    List<AbnormalRecordRow> listAbnormalRecords(@Param("taskId") long taskId, @Param("limit") int limit);

    /** 异常记录全量（导出）。 */
    @Select("SELECT row_no, validation_status, error_detail, raw_payload_json FROM import_temp_record"
            + " WHERE task_id = #{taskId} AND (discard_flag = 1 OR validation_status = 'FAIL')"
            + " ORDER BY row_no")
    @ConstructorArgs({
            @Arg(column = "row_no", javaType = Integer.class),
            @Arg(column = "validation_status", javaType = String.class),
            @Arg(column = "error_detail", javaType = String.class),
            @Arg(column = "raw_payload_json", javaType = String.class)
    })
    List<AbnormalRecordRow> listAllAbnormalRecords(@Param("taskId") long taskId);

    /** 异常记录总数（抽样页 total 口径）。 */
    @Select("SELECT COUNT(*) FROM import_temp_record"
            + " WHERE task_id = #{taskId} AND (discard_flag = 1 OR validation_status = 'FAIL')")
    long countAbnormalRecords(@Param("taskId") long taskId);

    record AbnormalRecordRow(Integer rowNo, String validationStatus, String errorDetail,
                             String rawPayloadJson) {
    }

    record TempRecordRow(Integer rowNo, String rawPayloadJson) {
    }

    record TaskSummary(Long id, String taskCode, String fileName, String fileObjectKey,
                       Long fileSizeBytes, Integer totalRecords, String status) {
    }

    /** 本周任务数按状态分组（created_at 归属自然周，周一 00:00 起）。 */
    @Select("SELECT COALESCE(SUM(status = 'COMPLETED'), 0) AS completed,"
            + " COALESCE(SUM(status = 'ANALYZING'), 0) AS analyzing,"
            + " COALESCE(SUM(status = 'PENDING'), 0) AS pending"
            + " FROM import_task WHERE created_at >= #{weekStart}")
    @ConstructorArgs({
            @Arg(column = "completed", javaType = Long.class),
            @Arg(column = "analyzing", javaType = Long.class),
            @Arg(column = "pending", javaType = Long.class)
    })
    WeekTaskCounts countWeekTasksByStatus(@Param("weekStart") LocalDateTime weekStart);

    /** 今日处理记录数：当日完成确认并进入校验入库/分析/完成/失败的任务记录总量。 */
    @Select("SELECT COALESCE(SUM(total_records), 0) FROM import_task"
            + " WHERE status IN ('ANALYZING', 'COMPLETED', 'FAILED')"
            + " AND confirmed_at >= #{dayStart} AND confirmed_at < #{dayEnd}")
    long sumTodayProcessedRecords(@Param("dayStart") LocalDateTime dayStart,
                                  @Param("dayEnd") LocalDateTime dayEnd);

    /** 今日去重后有效记录数（duplicate_flag=0，INV-01 不进统计的重复记录不计入）。 */
    @Select("SELECT COUNT(*) FROM job_record j JOIN import_task t ON t.id = j.task_id"
            + " WHERE j.duplicate_flag = 0"
            + " AND t.status IN ('ANALYZING', 'COMPLETED', 'FAILED')"
            + " AND t.confirmed_at >= #{dayStart} AND t.confirmed_at < #{dayEnd}")
    long countTodayValidRecords(@Param("dayStart") LocalDateTime dayStart,
                                @Param("dayEnd") LocalDateTime dayEnd);

    /** 最近一次自动分析元数据（无分析记录时返回 null，不伪造耗时/版本/优先级）。 */
    @Select("SELECT analysis_duration_ms, model_version, queue_priority FROM import_task"
            + " WHERE analysis_duration_ms IS NOT NULL"
            + " ORDER BY COALESCE(analyzed_at, finished_at, created_at) DESC LIMIT 1")
    @ConstructorArgs({
            @Arg(column = "analysis_duration_ms", javaType = Long.class),
            @Arg(column = "model_version", javaType = String.class),
            @Arg(column = "queue_priority", javaType = String.class)
    })
    LatestAnalysis findLatestAnalysis();

    /** 当前分析中的导入任务数（分析引擎运行状态判定）。 */
    @Select("SELECT COUNT(*) FROM import_task WHERE status = 'ANALYZING'")
    long countAnalyzingTasks();

    /** 对账：超过时限仍停留在分析中的导入任务（疑似消息丢失/死信，用于显式告警与重投）。 */
    @Select("SELECT id, task_code, total_records FROM import_task"
            + " WHERE status = 'ANALYZING' AND confirmed_at IS NOT NULL AND confirmed_at < #{cutoff}")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "task_code", javaType = String.class),
            @Arg(column = "total_records", javaType = Integer.class)
    })
    List<StaleAnalyzingTask> findStaleAnalyzing(@Param("cutoff") LocalDateTime cutoff);

    /** 打标重投：该任务去重后的有效记录数。 */
    @Select("SELECT COUNT(*) FROM job_record WHERE task_id = #{taskId} AND duplicate_flag = 0")
    long countValidRecords(@Param("taskId") long taskId);

    record StaleAnalyzingTask(Long id, String taskCode, Integer totalRecords) {
    }

    /** 最近一次自动分析任务对应的去重有效记录数（分析样本数口径，INV-01/INV-02）。 */
    @Select("SELECT COUNT(*) FROM job_record j WHERE j.duplicate_flag = 0 AND j.task_id = ("
            + " SELECT id FROM import_task WHERE analysis_duration_ms IS NOT NULL"
            + " ORDER BY COALESCE(analyzed_at, finished_at, created_at) DESC LIMIT 1)")
    long countLatestAnalysisSamples();

    /** 任务列表与搜索（文件/任务编码关键字 + 状态过滤，按创建时间倒序分页）。 */
    @Select("<script>"
            + "SELECT id, task_code, file_name, total_records, status, created_at FROM import_task"
            + "<where>"
            + "<if test='keyword != null'> AND (file_name LIKE CONCAT('%', #{keyword}, '%')"
            + " OR task_code LIKE CONCAT('%', #{keyword}, '%'))</if>"
            + "<if test='status != null'> AND status = #{status}</if>"
            + "</where>"
            + " ORDER BY created_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "task_code", javaType = String.class),
            @Arg(column = "file_name", javaType = String.class),
            @Arg(column = "total_records", javaType = Integer.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "created_at", javaType = LocalDateTime.class)
    })
    List<TaskListRow> pageTasks(@Param("keyword") String keyword, @Param("status") String status,
                                @Param("limit") int limit, @Param("offset") int offset);

    @Select("<script>"
            + "SELECT COUNT(*) FROM import_task"
            + "<where>"
            + "<if test='keyword != null'> AND (file_name LIKE CONCAT('%', #{keyword}, '%')"
            + " OR task_code LIKE CONCAT('%', #{keyword}, '%'))</if>"
            + "<if test='status != null'> AND status = #{status}</if>"
            + "</where>"
            + "</script>")
    long countTasks(@Param("keyword") String keyword, @Param("status") String status);

    /** 采集执行产生的导入任务（含采集任务关联与拉取字节数，collect_status=RUNNING）。 */
    @Insert("INSERT INTO import_task (task_code, file_name, file_object_key, file_size_bytes,"
            + " source_channel, total_records, status, batch_status, collect_task_id, collect_status,"
            + " fetched_bytes) VALUES (#{taskCode}, #{fileName}, #{fileObjectKey}, #{fileSizeBytes},"
            + " #{sourceChannel}, #{totalRecords}, #{status}, #{batchStatus}, #{collectTaskId},"
            + " #{collectStatus}, #{fetchedBytes})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertCollected(ImportTaskEntity task);

    /** 采集失败执行记录（无产出文件，file_name/file_size 为 NULL）。 */
    @Insert("INSERT INTO import_task (task_code, source_channel, total_records, status,"
            + " collect_task_id, collect_status, error_message)"
            + " VALUES (#{taskCode}, #{sourceChannel}, #{totalRecords}, #{status},"
            + " #{collectTaskId}, #{collectStatus}, #{errorMessage})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertFailedCollect(ImportTaskEntity task);

    /** 采集成功：记录导入量与成功状态。 */
    @Update("UPDATE import_task SET collect_status = 'SUCCESS', fetched_bytes = #{fetchedBytes}"
            + " WHERE id = #{id}")
    int markCollectSuccess(@Param("id") long id, @Param("fetchedBytes") long fetchedBytes);

    /** 采集失败：记录诊断信息；待处理任务同步转失败态（其余状态保持，状态机合法）。 */
    @Update("UPDATE import_task SET collect_status = 'FAILED', error_message = #{errorMessage},"
            + " status = CASE WHEN status = 'PENDING' THEN 'FAILED' ELSE status END"
            + " WHERE id = #{id}")
    int markCollectFailure(@Param("id") long id, @Param("errorMessage") String errorMessage);

    record WeekTaskCounts(Long completed, Long analyzing, Long pending) {
    }

    record LatestAnalysis(Long analysisDurationMs, String modelVersion, String queuePriority) {
    }

    record TaskListRow(Long id, String taskCode, String fileName, Integer totalRecords,
                       String status, LocalDateTime createdAt) {
    }
}
