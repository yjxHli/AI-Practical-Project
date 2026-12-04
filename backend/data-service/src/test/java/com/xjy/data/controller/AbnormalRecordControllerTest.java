package com.xjy.data.controller;

import com.xjy.data.model.PageVO;
import com.xjy.data.model.StagingRecordVO;
import com.xjy.data.service.AbnormalRecordService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T084：异常记录抽样查看/导出接口契约测试。
 * Implements: spec.md#REQ-05、INV-08；plan.md#3.2 /imports/tasks/{id}/abnormal-records。
 */
class AbnormalRecordControllerTest {

    private AbnormalRecordService abnormalRecordService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        abnormalRecordService = mock(AbnormalRecordService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new AbnormalRecordController(abnormalRecordService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("REQ-05 抽样查看：sampleSize 生效，返回异常记录页（记录 + 总数）")
    void req05_sampleAbnormalRecords() throws Exception {
        when(abnormalRecordService.page(1L, 2)).thenReturn(new PageVO<>(List.of(
                new StagingRecordVO(2, "FAIL", "缺失必填字段：工作地点",
                        Map.of("companyName", "A公司"))), 5L));

        mockMvc.perform(get("/api/v1/imports/tasks/1/abnormal-records").param("sampleSize", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].rowNo").value(2))
                .andExpect(jsonPath("$.data.records[0].validationStatus").value("FAIL"))
                .andExpect(jsonPath("$.data.records[0].errorDetail").value("缺失必填字段：工作地点"))
                .andExpect(jsonPath("$.data.records[0].fields.companyName").value("A公司"));

        verify(abnormalRecordService).page(1L, 2);
    }

    @Test
    @DisplayName("REQ-05 导出：export=true 返回 CSV 文件流（附件下载头 + 内容可读）")
    void req05_exportCsvFile() throws Exception {
        byte[] csv = "\"行号\",\"校验状态\",\"错误原因\",\"公司名称\",\"岗位名称\"\n"
                .getBytes(StandardCharsets.UTF_8);
        when(abnormalRecordService.export(1L))
                .thenReturn(new AbnormalRecordService.ExportFile("abnormal-records-IMP-1.csv", csv));

        byte[] body = mockMvc.perform(get("/api/v1/imports/tasks/1/abnormal-records").param("export", "true"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        containsString("attachment; filename=\"abnormal-records-IMP-1.csv\"")))
                .andExpect(header().string("Content-Type", containsString("text/csv")))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(new String(body, StandardCharsets.UTF_8)).contains("\"行号\",\"校验状态\"");
    }

    @Test
    @DisplayName("REQ-05 任务不存在：异常记录接口显式 404")
    void req05_taskMissing_notFound() throws Exception {
        when(abnormalRecordService.page(9L, 20))
                .thenThrow(new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: 9"));

        mockMvc.perform(get("/api/v1/imports/tasks/9/abnormal-records"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
