package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.StagingRecordVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T084：异常记录服务测试（抽样参数生效、仅临时表异常数据、CSV 导出可获取文件）。
 * Implements: spec.md#REQ-05、INV-08；plan.md#3.2 /imports/tasks/{id}/abnormal-records。
 */
class AbnormalRecordServiceTest {

    private static final long TASK_ID = 1L;

    private final ImportTaskMapper importTaskMapper = mock(ImportTaskMapper.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private AbnormalRecordService service;

    @BeforeEach
    void setUp() {
        when(importTaskMapper.findTaskById(TASK_ID)).thenReturn(new ImportTaskMapper.TaskSummary(
                TASK_ID, "IMP-1", "jobs.csv", "/tmp/jobs.csv", 24L, 3, "ANALYZING"));
        service = new AbnormalRecordService(importTaskMapper, objectMapper);
    }

    @Test
    @DisplayName("REQ-05 异常记录抽样：按 sampleSize 取临时表异常数据，total 为异常总数")
    void req05_sampleAbnormalRecords() throws Exception {
        when(importTaskMapper.listAbnormalRecords(TASK_ID, 2)).thenReturn(List.of(
                new ImportTaskMapper.AbnormalRecordRow(2, "FAIL", "缺失必填字段：工作地点",
                        "{\"companyName\":\"A公司\",\"jobName\":\"Java开发\"}"),
                new ImportTaskMapper.AbnormalRecordRow(3, "FAIL", "行业缺失且未确认",
                        "{\"companyName\":\"B公司\",\"jobName\":\"测试\"}")));
        when(importTaskMapper.countAbnormalRecords(TASK_ID)).thenReturn(5L);

        PageVO<StagingRecordVO> page = service.page(TASK_ID, 2);

        verify(importTaskMapper).listAbnormalRecords(TASK_ID, 2);
        assertThat(page.total()).isEqualTo(5L);
        assertThat(page.records()).hasSize(2);
        assertThat(page.records().get(0).rowNo()).isEqualTo(2);
        assertThat(page.records().get(0).errorDetail()).isEqualTo("缺失必填字段：工作地点");
        assertThat(page.records().get(0).fields()).containsEntry("companyName", "A公司");
    }

    @Test
    @DisplayName("REQ-05 抽样数量非法：显式 400，不静默返回空页")
    void req05_invalidSampleSize_rejected() {
        assertThatThrownBy(() -> service.page(TASK_ID, 0))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    @DisplayName("REQ-05 异常记录导出：CSV 含表头与异常行，文件名含任务编码")
    void req05_exportCsv() throws Exception {
        when(importTaskMapper.listAllAbnormalRecords(TASK_ID)).thenReturn(List.of(
                new ImportTaskMapper.AbnormalRecordRow(2, "FAIL", "缺失必填字段：\"工作地点\"",
                        "{\"companyName\":\"A公司,南京\",\"jobName\":\"Java开发\"}")));

        AbnormalRecordService.ExportFile file = service.export(TASK_ID);

        assertThat(file.fileName()).isEqualTo("abnormal-records-IMP-1.csv");
        String csv = new String(file.content(), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\"行号\",\"校验状态\",\"错误原因\",\"公司名称\",\"岗位名称\"");
        assertThat(csv).contains("\"2\",\"FAIL\"");
        assertThat(csv).contains("\"缺失必填字段：\"\"工作地点\"\"\"");
        assertThat(csv).contains("\"A公司,南京\"");
    }

    @Test
    @DisplayName("REQ-05 任务不存在：抽样/导出显式 404")
    void req05_taskMissing_notFound() {
        when(importTaskMapper.findTaskById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.page(9L, 20))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> service.export(9L))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }
}
