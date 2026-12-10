package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.config.ImportProperties;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.CompanyIndustryCandidateVO;
import com.xjy.data.model.ImportTaskEntity;
import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.ImportTempRecordEntity;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 上传完成后的临时任务生成：格式校验、标准 15 字段脱敏保留、批内去重、行业文件优先/缺省企业匹配。
 * 解析统一由 {@link ImportFileParser} 提供（流式），本类负责任务落库与人工确认数据组装。
 * Implements: spec.md#REQ-03、REQ-04、AC-04；plan.md#3.2 /imports/upload/{uploadId}/complete、db-design.md#TABLE-12/TABLE-13。
 */
@Service
public class ImportTaskService {

    private static final String SOURCE_CHANNEL_MANUAL = "人工导入";
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_FAILED = "FAILED";
    private static final String STATUS_COLLECT_RUNNING = "RUNNING";
    private static final String BATCH_PENDING = "PENDING";

    private final ImportTaskMapper importTaskMapper;
    private final ImportFileParser importFileParser;
    private final ImportProperties importProperties;
    private final Clock clock;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ImportTaskService(ImportTaskMapper importTaskMapper, ImportFileParser importFileParser,
                             ImportProperties importProperties, Clock clock) {
        this.importTaskMapper = importTaskMapper;
        this.importFileParser = importFileParser;
        this.importProperties = importProperties;
        this.clock = clock;
    }

    @Transactional
    public ImportTaskVO createFromUpload(Path storedFile, String fileName, long fileSizeBytes) {
        // 按表头签名识别 A~G 来源表；无法唯一识别时按人工导入处理（不误判）。
        String sourceChannel = SourceTableDetector.detect(
                importFileParser.readPreview(storedFile, fileName).headers());
        return createTask(storedFile, fileName, fileSizeBytes,
                sourceChannel == null ? SOURCE_CHANNEL_MANUAL : sourceChannel, null);
    }

    /**
     * 采集任务产出文件的导入任务：来源渠道取采集配置，并与采集任务关联供执行记录追溯。
     * Implements: spec.md#REQ-75、AC-93；db-design.md#TABLE-12（collect_task_id/collect_status）。
     */
    @Transactional
    public ImportTaskVO createFromCollect(Path storedFile, String fileName, long fileSizeBytes,
                                          long collectTaskId, String sourceChannel) {
        if (sourceChannel == null || sourceChannel.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "采集来源渠道不能为空");
        }
        return createTask(storedFile, fileName, fileSizeBytes, sourceChannel.trim(), collectTaskId);
    }

    /** 采集失败显式落一条 FAILED 执行记录（无产出文件），供任务列表追溯与再次重试。 */
    @Transactional
    public void createFailedCollectTask(long collectTaskId, String sourceChannel, String errorMessage) {
        ImportTaskEntity task = new ImportTaskEntity();
        task.setTaskCode(nextTaskCode());
        task.setSourceChannel(sourceChannel);
        task.setTotalRecords(0);
        task.setStatus(STATUS_FAILED);
        task.setCollectTaskId(collectTaskId);
        task.setCollectStatus(STATUS_FAILED);
        task.setErrorMessage(errorMessage);
        importTaskMapper.insertFailedCollect(task);
    }

    private ImportTaskVO createTask(Path storedFile, String fileName, long fileSizeBytes,
                                    String sourceChannel, Long collectTaskId) {
        if (storedFile == null || !Files.isRegularFile(storedFile)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "上传文件不存在，无法生成导入任务");
        }
        if (fileSizeBytes > importProperties.getLargeFileThreshold().toBytes()) {
            return createLargeFileTask(storedFile, fileName, fileSizeBytes, sourceChannel,
                    collectTaskId);
        }
        List<ImportFileParser.ParsedRow> dataRows = new ArrayList<>();
        importFileParser.parse(storedFile, fileName, dataRows::add);
        if (dataRows.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件未解析到有效数据行（或表头不匹配标准字段）");
        }

        List<ImportTempRecordEntity> records = buildTempRecords(dataRows);
        List<CompanyIndustryCandidateVO> companyIndustries = resolveCompanyIndustries(dataRows, records);

        ImportTaskEntity task = newTask(fileName, storedFile, fileSizeBytes, sourceChannel,
                dataRows.size());
        persistTask(task, collectTaskId);
        records.forEach(record -> record.setTaskId(task.getId()));
        importTaskMapper.insertTempRecords(records);

        return new ImportTaskVO(task.getId(), task.getTaskCode(), fileName, fileSizeBytes,
                dataRows.size(), STATUS_PENDING, companyIndustries);
    }

    /**
     * 大文件只落任务、不解析：由 largeFileOrchestrationJob 分批写入临时表（断点续跑），
     * 解析完成后才允许人工触发校验入库。
     * Implements: spec.md#NFR-09、AC-87；plan.md#1.4 AD-10。
     */
    private ImportTaskVO createLargeFileTask(Path storedFile, String fileName, long fileSizeBytes,
                                             String sourceChannel, Long collectTaskId) {
        ImportTaskEntity task = newTask(fileName, storedFile, fileSizeBytes, sourceChannel, 0);
        task.setBatchStatus(BATCH_PENDING);
        persistTask(task, collectTaskId);
        return new ImportTaskVO(task.getId(), task.getTaskCode(), fileName, fileSizeBytes,
                0, STATUS_PENDING, List.of());
    }

    private ImportTaskEntity newTask(String fileName, Path storedFile, long fileSizeBytes,
                                     String sourceChannel, int totalRecords) {
        ImportTaskEntity task = new ImportTaskEntity();
        task.setTaskCode(nextTaskCode());
        task.setFileName(fileName);
        task.setFileObjectKey(storedFile.toString());
        task.setFileSizeBytes(fileSizeBytes);
        task.setSourceChannel(sourceChannel);
        task.setTotalRecords(totalRecords);
        task.setStatus(STATUS_PENDING);
        return task;
    }

    private void persistTask(ImportTaskEntity task, Long collectTaskId) {
        if (collectTaskId == null) {
            importTaskMapper.insert(task);
        } else {
            task.setCollectTaskId(collectTaskId);
            task.setCollectStatus(STATUS_COLLECT_RUNNING);
            task.setFetchedBytes(task.getFileSizeBytes());
            importTaskMapper.insertCollected(task);
        }
        if (task.getId() == null) {
            throw new IllegalStateException("导入任务主键回填失败: " + task.getTaskCode());
        }
    }

    private String nextTaskCode() {
        String prefix = "IMP-" + LocalDate.now(clock).format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        return prefix + String.format("%03d", importTaskMapper.maxDailySequence(prefix) + 1);
    }

    private List<ImportTempRecordEntity> buildTempRecords(List<ImportFileParser.ParsedRow> dataRows) {
        Map<String, Integer> firstRowByKey = new HashMap<>();
        List<ImportTempRecordEntity> records = new ArrayList<>();
        for (ImportFileParser.ParsedRow row : dataRows) {
            String key = ImportRecordPolicy.dedupeKey(row.payload());
            Integer firstRow = key == null ? null : firstRowByKey.putIfAbsent(key, row.rowNo());
            boolean duplicate = firstRow != null;
            records.add(new ImportTempRecordEntity(row.rowNo(), toJson(row.payload()),
                    duplicate ? "FAIL" : "PASS", duplicate,
                    duplicate ? "批内重复数据（与第 " + firstRow + " 行重复）" : null));
        }
        return records;
    }

    private List<CompanyIndustryCandidateVO> resolveCompanyIndustries(
            List<ImportFileParser.ParsedRow> dataRows, List<ImportTempRecordEntity> records) {
        List<String> pendingNames = new ArrayList<>();
        for (int index = 0; index < dataRows.size(); index++) {
            if (records.get(index).isDiscardFlag()) {
                continue;
            }
            Map<String, String> payload = dataRows.get(index).payload();
            String companyName = payload.getOrDefault("companyName", "");
            String industry = payload.getOrDefault("industry", "");
            if (!companyName.isEmpty() && industry.isEmpty() && !pendingNames.contains(companyName)) {
                pendingNames.add(companyName);
            }
        }
        if (pendingNames.isEmpty()) {
            return List.of();
        }
        Map<String, String> matched = new HashMap<>();
        for (ImportTaskMapper.CompanyIndustry company : importTaskMapper.findIndustries(pendingNames)) {
            if (company.companyName() != null && company.industry() != null
                    && !company.industry().isBlank()) {
                matched.putIfAbsent(company.companyName(), company.industry());
            }
        }
        List<CompanyIndustryCandidateVO> candidates = new ArrayList<>();
        for (String companyName : pendingNames) {
            String industry = matched.get(companyName);
            candidates.add(new CompanyIndustryCandidateVO(companyName, industry, industry == null));
        }
        return candidates;
    }

    private String toJson(Map<String, String> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("临时记录序列化失败", ex);
        }
    }
}
