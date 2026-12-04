package com.xjy.data.service;

import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.CompanyIndustryCandidateVO;
import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.MappingConfirmCommand;
import com.xjy.storage.FileStorageClient;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/**
 * 人工确认链路：提交映射+企业行业确认（仅保存，任务保持待处理）；未确认显式拒绝；放弃匹配终止导入。
 * 保存映射写入 Redis 缓存；仅文件未提供行业的企业需要确认并回写 company.industry；
 * 校验入库由用户显式点击“开始数据校验”触发（spec v2.50.0、2026-12-04 用户裁决）。
 * Implements: spec.md#REQ-04、AC-05、AC-77、UH-02；plan.md#3.2 PUT /imports/tasks/{id}/mapping。
 */
@Service
public class MappingConfirmService {

    private static final String STATUS_PENDING = ImportTaskStateMachine.Status.PENDING.name();

    private final ImportTaskMapper importTaskMapper;
    private final FieldMappingService fieldMappingService;
    private final FileStorageClient fileStorageClient;

    public MappingConfirmService(ImportTaskMapper importTaskMapper,
                                 FieldMappingService fieldMappingService,
                                 FileStorageClient fileStorageClient) {
        this.importTaskMapper = importTaskMapper;
        this.fieldMappingService = fieldMappingService;
        this.fileStorageClient = fileStorageClient;
    }

    @Transactional
    public ImportTaskVO confirm(long taskId, MappingConfirmCommand command) {
        ImportTaskMapper.TaskSummary task = requirePendingTask(taskId);
        List<MappingConfirmCommand.Rule> rules = validateRules(command);
        List<MappingConfirmCommand.Industry> industries = validateIndustries(taskId, command);

        for (MappingConfirmCommand.Rule rule : rules) {
            if (rule.targetField() != null && !rule.targetField().isBlank()) {
                fieldMappingService.cacheMapping(rule.sourceCol().trim(), rule.targetField().trim());
            }
        }
        for (MappingConfirmCommand.Industry industry : industries) {
            importTaskMapper.upsertCompanyIndustry(
                    industry.companyName().trim(), industry.industry().trim());
        }
        List<CompanyIndustryCandidateVO> confirmed = industries.stream()
                .map(industry -> new CompanyIndustryCandidateVO(
                        industry.companyName().trim(), industry.industry().trim(), false))
                .toList();
        return new ImportTaskVO(task.id(), task.taskCode(), task.fileName(), task.fileSizeBytes(),
                task.totalRecords(), STATUS_PENDING, confirmed);
    }

    /** 用户放弃匹配：删除临时任务与上传临时文件，导入终止，不产生任何入库数据。 */
    @Transactional
    public void discard(long taskId) {
        ImportTaskMapper.TaskSummary task = requirePendingTask(taskId);
        if (task.fileObjectKey() != null && !task.fileObjectKey().isBlank()) {
            fileStorageClient.deleteFile(Path.of(task.fileObjectKey()));
        }
        importTaskMapper.deleteTempRecords(taskId);
        importTaskMapper.deleteTask(taskId);
    }

    private ImportTaskMapper.TaskSummary requirePendingTask(long taskId) {
        ImportTaskMapper.TaskSummary task = importTaskMapper.findTaskById(taskId);
        if (task == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: " + taskId);
        }
        if (!STATUS_PENDING.equals(task.status())) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "仅待处理任务可确认或放弃映射，当前状态=" + task.status());
        }
        return task;
    }

    private List<MappingConfirmCommand.Rule> validateRules(MappingConfirmCommand command) {
        if (command == null || command.rules() == null || command.rules().isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "映射规则不能为空");
        }
        Set<String> sourceCols = new HashSet<>();
        Set<String> targetFields = new HashSet<>();
        for (MappingConfirmCommand.Rule rule : command.rules()) {
            if (rule == null || rule.sourceCol() == null || rule.sourceCol().isBlank()) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "映射规则缺少源字段名");
            }
            String sourceCol = rule.sourceCol().trim();
            if (!rule.confirmed()) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "存在未确认字段：" + sourceCol);
            }
            if (!sourceCols.add(sourceCol)) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "源字段重复：" + sourceCol);
            }
            if (rule.targetField() != null && !rule.targetField().isBlank()
                    && !targetFields.add(rule.targetField().trim())) {
                throw new ApiException(ErrorCode.PARAM_INVALID,
                        "多个源字段映射到同一标准字段：" + rule.targetField().trim());
            }
        }
        return command.rules();
    }

    /** 校验并归集企业行业确认：所有提交项须确认且非空；文件缺省行业的企业必须全部确认。 */
    private List<MappingConfirmCommand.Industry> validateIndustries(long taskId,
                                                                   MappingConfirmCommand command) {
        Map<String, MappingConfirmCommand.Industry> submitted = new LinkedHashMap<>();
        List<MappingConfirmCommand.Industry> entries =
                command == null || command.companyIndustries() == null
                        ? List.of() : command.companyIndustries();
        for (MappingConfirmCommand.Industry industry : entries) {
            if (industry == null || industry.companyName() == null || industry.companyName().isBlank()) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "企业行业确认缺少企业名称");
            }
            String companyName = industry.companyName().trim();
            if (!industry.confirmed()) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "企业行业未确认：" + companyName);
            }
            if (industry.industry() == null || industry.industry().isBlank()) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "企业行业不能为空：" + companyName);
            }
            submitted.putIfAbsent(companyName, industry);
        }
        for (String required : importTaskMapper.findCompanyNamesWithoutIndustry(taskId)) {
            if (required == null || required.isBlank()) {
                continue;
            }
            String companyName = required.trim();
            if (!submitted.containsKey(companyName)) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "企业行业未确认：" + companyName);
            }
        }
        return List.copyOf(submitted.values());
    }
}
