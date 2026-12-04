package com.xjy.data.service;

import com.xjy.data.mapper.ImportResultMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.ImportResultVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T086：导入结果面板服务测试（四统计标签、岗位分页、四质量指标、"标注进行中"）。
 * Implements: spec.md#REQ-06、AC-80、ASM-09、INV-09；plan.md#3.2 ImportResultVO。
 */
class ImportResultServiceTest {

    private static final long TASK_ID = 1L;

    private final ImportTaskMapper importTaskMapper = mock(ImportTaskMapper.class);
    private final ImportResultMapper importResultMapper = mock(ImportResultMapper.class);
    private ImportResultService service;

    @BeforeEach
    void setUp() {
        when(importTaskMapper.findTaskById(TASK_ID)).thenReturn(new ImportTaskMapper.TaskSummary(
                TASK_ID, "IMP-1", "jobs.csv", "/tmp/jobs.csv", 24L, 10, "ANALYZING"));
        service = new ImportResultService(importTaskMapper, importResultMapper);
    }

    @Test
    @DisplayName("AC-80 结果面板：四统计标签 + 岗位分页 + 四质量指标，打标未完成时归一化完整度=标注进行中")
    void ac80_resultPanel_contractAndLabelingInProgress() {
        stubCounts(10, 6, 2, 1, 8, 3, 4, 1);
        when(importResultMapper.pageJobs(TASK_ID, 10, 0)).thenReturn(List.of(
                new ImportResultMapper.JobBriefRow(100L, "Java开发工程师", "南京", "10-15K"),
                new ImportResultMapper.JobBriefRow(101L, "测试工程师", "苏州", null)));
        when(importResultMapper.listImportedTags(TASK_ID)).thenReturn(List.of(
                new ImportResultMapper.JobTagRow(100L, "Java"),
                new ImportResultMapper.JobTagRow(100L, "Spring")));

        ImportResultVO result = service.result(TASK_ID, 1, 10);

        assertThat(result.totalRecords()).isEqualTo(10);
        assertThat(result.validRecords()).isEqualTo(6);
        assertThat(result.duplicateRecords()).isEqualTo(2);
        assertThat(result.missingFieldRecords()).isEqualTo(1);
        assertThat(result.jobPage().total()).isEqualTo(6);
        assertThat(result.jobPage().records()).hasSize(2);
        assertThat(result.jobPage().records().get(0).rawTags()).containsExactly("Java", "Spring");
        assertThat(result.jobPage().records().get(0).validated()).isTrue();
        assertThat(result.jobPage().records().get(1).rawTags()).isEmpty();
        assertThat(result.quality().requiredFieldCompleteRate()).isEqualTo(80.0);
        assertThat(result.quality().duplicateJobCount()).isEqualTo(2);
        assertThat(result.quality().abnormalSalaryCount()).isEqualTo(1);
        assertThat(result.quality().tagNormalizationRate()).isEqualTo("标注进行中");
    }

    @Test
    @DisplayName("AC-80 打标完成后：归一化完整度给出百分比（保留 1 位小数）")
    void ac80_labelingDone_tagNormalizationRateNumeric() {
        stubCounts(10, 6, 2, 1, 8, 0, 4, 1);
        when(importResultMapper.pageJobs(TASK_ID, 10, 0)).thenReturn(List.of());

        ImportResultVO result = service.result(TASK_ID, 1, 10);

        assertThat(result.quality().tagNormalizationRate()).isEqualTo(66.7);
    }

    @Test
    @DisplayName("AC-80 分页参数生效：第 2 页每页 5 条按 offset 下推；无有效记录时归一化完整度显式无法计算")
    void ac80_paginationAndZeroDenominator() {
        stubCounts(3, 0, 0, 0, 0, 0, 0, 0);
        when(importResultMapper.pageJobs(TASK_ID, 5, 5)).thenReturn(List.of());

        ImportResultVO result = service.result(TASK_ID, 2, 5);

        verify(importResultMapper).pageJobs(TASK_ID, 5, 5);
        assertThat(result.quality().requiredFieldCompleteRate()).isEqualTo(0.0);
        assertThat(result.quality().tagNormalizationRate()).isNull();
    }

    @Test
    @DisplayName("AC-80 分页参数非法/任务不存在：显式 400/404")
    void ac80_invalidRequest_rejected() {
        assertThatThrownBy(() -> service.result(TASK_ID, 0, 10))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));

        when(importTaskMapper.findTaskById(9L)).thenReturn(null);
        assertThatThrownBy(() -> service.result(9L, 1, 10))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    private void stubCounts(long total, long valid, long duplicate, long missing,
                            long requiredComplete, long pendingLabeling, long normalized, long abnormalSalary) {
        when(importResultMapper.countBatchRecords(TASK_ID)).thenReturn(total);
        when(importResultMapper.countValidRecords(TASK_ID)).thenReturn(valid);
        when(importResultMapper.countDuplicateRecords(TASK_ID)).thenReturn(duplicate);
        when(importResultMapper.countMissingFieldRecords(TASK_ID)).thenReturn(missing);
        when(importResultMapper.countRequiredFieldComplete(TASK_ID)).thenReturn(requiredComplete);
        when(importResultMapper.countPendingLabeling(TASK_ID)).thenReturn(pendingLabeling);
        when(importResultMapper.countNormalizedJobs(TASK_ID)).thenReturn(normalized);
        when(importResultMapper.countAbnormalSalary(TASK_ID)).thenReturn(abnormalSalary);
    }
}
