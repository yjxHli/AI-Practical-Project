package com.xjy.data.service;

import com.xjy.data.mapper.ImportResultMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.ImportQualityVO;
import com.xjy.data.model.ImportResultVO;
import com.xjy.data.model.JobBriefVO;
import com.xjy.data.model.PageVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 导入结果面板：四统计标签 + 岗位分页 + 四质量指标；口径为本次导入批次（ASM-09），
 * 打标未完成时技能标签归一化完整度显式"标注进行中"（INV-09）。
 * Implements: spec.md#REQ-06、AC-80、ASM-09、INV-09；plan.md#3.2 ImportResultVO。
 */
@Service
public class ImportResultService {

    private static final String LABELING_IN_PROGRESS = "标注进行中";

    private final ImportTaskMapper importTaskMapper;
    private final ImportResultMapper importResultMapper;

    public ImportResultService(ImportTaskMapper importTaskMapper, ImportResultMapper importResultMapper) {
        this.importTaskMapper = importTaskMapper;
        this.importResultMapper = importResultMapper;
    }

    public ImportResultVO result(long taskId, int page, int pageSize) {
        if (page < 1 || pageSize < 1) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "分页参数非法：page=" + page + "，pageSize=" + pageSize);
        }
        if (importTaskMapper.findTaskById(taskId) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: " + taskId);
        }
        long totalRecords = importResultMapper.countBatchRecords(taskId);
        long validRecords = importResultMapper.countValidRecords(taskId);
        long duplicateRecords = importResultMapper.countDuplicateRecords(taskId);
        long missingFieldRecords = importResultMapper.countMissingFieldRecords(taskId);

        PageVO<JobBriefVO> jobPage = jobPage(taskId, page, pageSize, validRecords);
        ImportQualityVO quality = new ImportQualityVO(
                rate(importResultMapper.countRequiredFieldComplete(taskId), totalRecords),
                duplicateRecords,
                importResultMapper.countAbnormalSalary(taskId),
                tagNormalizationRate(taskId, validRecords));
        return new ImportResultVO(totalRecords, validRecords, duplicateRecords, missingFieldRecords,
                jobPage, quality);
    }

    private PageVO<JobBriefVO> jobPage(long taskId, int page, int pageSize, long validRecords) {
        List<ImportResultMapper.JobBriefRow> rows =
                importResultMapper.pageJobs(taskId, pageSize, (page - 1) * pageSize);
        Map<Long, List<String>> tagsByJob = new HashMap<>();
        for (ImportResultMapper.JobTagRow tag : importResultMapper.listImportedTags(taskId)) {
            tagsByJob.computeIfAbsent(tag.jobId(), key -> new ArrayList<>()).add(tag.tagName());
        }
        List<JobBriefVO> jobs = rows.stream()
                .map(row -> new JobBriefVO(row.jobName(), row.city(), row.salary(),
                        tagsByJob.getOrDefault(row.id(), List.of()), true))
                .toList();
        return new PageVO<>(jobs, validRecords);
    }

    /** 打标未完成 → "标注进行中"；完成后按已产出抽取标签的有效岗位占比给出百分比。 */
    private Object tagNormalizationRate(long taskId, long validRecords) {
        if (importResultMapper.countPendingLabeling(taskId) > 0) {
            return LABELING_IN_PROGRESS;
        }
        return rate(importResultMapper.countNormalizedJobs(taskId), validRecords);
    }

    /** 百分比保留 1 位小数；分母为 0 时返回 null（前端显示“无法计算”，不伪造 0%）。 */
    private static Double rate(long part, long total) {
        if (total <= 0) {
            return null;
        }
        return BigDecimal.valueOf(part * 100.0 / total)
                .setScale(1, RoundingMode.HALF_UP)
                .doubleValue();
    }
}
