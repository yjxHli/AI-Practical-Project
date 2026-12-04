package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.config.ImportProperties;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.ImportTempRecordEntity;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 大文件流式分批处理器：按配置阈值（默认 500MB）切批读取/解析/写入临时表，批次内本地事务；
 * 断点续跑游标取该任务已入库临时记录的最大行号；系统级批次失败写诊断后显式抛出，已提交批次保留。
 * Implements: spec.md#NFR-09、AC-87；plan.md#1.4 AD-10、#2.5 事务边界。
 */
@Service
public class ImportBatchProcessor {

    private static final Logger log = LoggerFactory.getLogger(ImportBatchProcessor.class);

    private final ImportTaskMapper importTaskMapper;
    private final ImportFileParser importFileParser;
    private final ImportBatchWriter importBatchWriter;
    private final ImportProperties importProperties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ImportBatchProcessor(ImportTaskMapper importTaskMapper, ImportFileParser importFileParser,
                                ImportBatchWriter importBatchWriter, ImportProperties importProperties) {
        this.importTaskMapper = importTaskMapper;
        this.importFileParser = importFileParser;
        this.importBatchWriter = importBatchWriter;
        this.importProperties = importProperties;
    }

    /**
     * 处理指定导入任务的源文件并返回本次执行结果（不创建/不改变任务状态，仅推进已处理记录数）。
     */
    public BatchOutcome process(long taskId, Path file, String fileName) {
        Integer cursor = importTaskMapper.maxRowNo(taskId);
        int resumedFromRowNo = cursor == null ? 0 : cursor;
        BatchBuffer buffer = new BatchBuffer(taskId);
        try {
            importFileParser.parse(file, fileName, row -> {
                if (row.rowNo() > resumedFromRowNo) {
                    buffer.add(row);
                }
            });
            buffer.flush();
        } catch (RuntimeException ex) {
            importTaskMapper.updateErrorMessage(taskId, "导入分批处理失败：" + ex.getMessage());
            if (ex instanceof ApiException apiException) {
                throw apiException;
            }
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "导入分批处理失败：" + ex.getMessage());
        }
        log.info("导入分批处理完成 taskId={}, resumedFromRowNo={}, writtenRecords={}, batches={}",
                taskId, resumedFromRowNo, buffer.written, buffer.batches);
        return new BatchOutcome(resumedFromRowNo, buffer.written, buffer.batches);
    }

    /** 处理结果：resumedFromRowNo 为续跑起点（0 表示首次处理）。 */
    public record BatchOutcome(int resumedFromRowNo, int writtenRecords, int batches) {
    }

    private final class BatchBuffer {

        private final long taskId;
        private final long batchBytes;
        private final List<ImportTempRecordEntity> records = new ArrayList<>();
        private final Map<String, Integer> firstRowByKey = new HashMap<>();
        private long bytes;
        private int written;
        private int batches;

        private BatchBuffer(long taskId) {
            this.taskId = taskId;
            this.batchBytes = Math.max(1L, importProperties.getBatchSize().toBytes());
        }

        private void add(ImportFileParser.ParsedRow row) {
            String key = ImportRecordPolicy.dedupeKey(row.payload());
            Integer firstRow = key == null ? null : firstRowByKey.putIfAbsent(key, row.rowNo());
            boolean duplicate = firstRow != null;
            String payload = toJson(row.payload());
            records.add(new ImportTempRecordEntity(row.rowNo(), payload,
                    duplicate ? "FAIL" : "PASS", duplicate,
                    duplicate ? "批内重复数据（与第 " + firstRow + " 行重复）" : null));
            bytes += payload.getBytes(StandardCharsets.UTF_8).length;
            if (bytes >= batchBytes) {
                flush();
            }
        }

        private void flush() {
            if (records.isEmpty()) {
                return;
            }
            importBatchWriter.append(taskId, List.copyOf(records));
            written += records.size();
            batches++;
            records.clear();
            firstRowByKey.clear();
            bytes = 0;
        }
    }

    private String toJson(Map<String, String> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("临时记录序列化失败", ex);
        }
    }
}
