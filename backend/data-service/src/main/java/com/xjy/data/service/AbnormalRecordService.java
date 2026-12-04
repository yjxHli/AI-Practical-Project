package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.StagingRecordVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 异常记录：仅展示临时表中废弃/校验不通过的数据（INV-08），支持抽样查看与 CSV 导出。
 * Implements: spec.md#REQ-05、INV-08；plan.md#3.2 /imports/tasks/{id}/abnormal-records。
 */
@Service
public class AbnormalRecordService {

    private static final String[] EXPORT_HEADERS = {"行号", "校验状态", "错误原因", "公司名称", "岗位名称"};

    private final ImportTaskMapper importTaskMapper;
    private final ObjectMapper objectMapper;

    public AbnormalRecordService(ImportTaskMapper importTaskMapper, ObjectMapper objectMapper) {
        this.importTaskMapper = importTaskMapper;
        this.objectMapper = objectMapper;
    }

    public PageVO<StagingRecordVO> page(long taskId, int sampleSize) {
        ImportTaskMapper.TaskSummary task = requireTask(taskId);
        if (sampleSize <= 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "抽样数量必须为正数：" + sampleSize);
        }
        List<StagingRecordVO> records = importTaskMapper.listAbnormalRecords(taskId, sampleSize).stream()
                .map(this::toView)
                .toList();
        long total = importTaskMapper.countAbnormalRecords(task.id());
        return new PageVO<>(records, total);
    }

    public ExportFile export(long taskId) {
        ImportTaskMapper.TaskSummary task = requireTask(taskId);
        String content = buildCsv(importTaskMapper.listAllAbnormalRecords(taskId));
        return new ExportFile("abnormal-records-" + task.taskCode() + ".csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    public record ExportFile(String fileName, byte[] content) {
    }

    private ImportTaskMapper.TaskSummary requireTask(long taskId) {
        ImportTaskMapper.TaskSummary task = importTaskMapper.findTaskById(taskId);
        if (task == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: " + taskId);
        }
        return task;
    }

    private StagingRecordVO toView(ImportTaskMapper.AbnormalRecordRow row) {
        return new StagingRecordVO(row.rowNo(), row.validationStatus(), row.errorDetail(),
                readFields(row));
    }

    private Map<String, String> readFields(ImportTaskMapper.AbnormalRecordRow row) {
        try {
            return objectMapper.readValue(row.rawPayloadJson(),
                    new TypeReference<LinkedHashMap<String, String>>() {
                    });
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "异常记录第 " + row.rowNo() + " 行载荷解析失败：" + ex.getOriginalMessage());
        }
    }

    private String buildCsv(List<ImportTaskMapper.AbnormalRecordRow> rows) {
        StringBuilder csv = new StringBuilder();
        for (String header : EXPORT_HEADERS) {
            csv.append(csvCell(header)).append(',');
        }
        csv.setLength(csv.length() - 1);
        csv.append('\n');
        for (ImportTaskMapper.AbnormalRecordRow row : rows) {
            Map<String, String> fields = readFields(row);
            csv.append(csvCell(String.valueOf(row.rowNo()))).append(',')
                    .append(csvCell(row.validationStatus())).append(',')
                    .append(csvCell(row.errorDetail())).append(',')
                    .append(csvCell(fields.get("companyName"))).append(',')
                    .append(csvCell(fields.get("jobName"))).append('\n');
        }
        return csv.toString();
    }

    /** CSV 单元格统一加引号并转义内部引号，避免逗号/换行破坏列结构。 */
    private static String csvCell(String value) {
        String text = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + text + "\"";
    }
}
