package com.xjy.data.controller;

import com.xjy.data.service.DataQualityService;
import com.xjy.data.service.JobFamilyService;
import com.xjy.data.service.ManualRecordService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 岗位族人工校正与 INV-04 写入口隔离断言。
 * Implements: spec.md#REQ-11、AC-13、INV-04、ASM-01；plan.md#3.2 /api/v1/data/records/{id}/job-family。
 */
class JobFamilyCorrectionTest {

    private JobFamilyService jobFamilyService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jobFamilyService = mock(JobFamilyService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new JobFamilyController(jobFamilyService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-13 岗位族人工校正：校正后以人工岗位族为准（AI 已归类为 SOFTWARE_RD，人工改为 DATA_AI）")
    void ac13_manualCorrectionOverridesAiJobFamily() throws Exception {
        mockMvc.perform(put("/api/v1/data/records/9/job-family")
                        .contentType("application/json")
                        .content("{\"jobFamily\":\"DATA_AI\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        verify(jobFamilyService).correct(9L, "DATA_AI");
    }

    @Test
    @DisplayName("AC-13 岗位族人工校正：非法岗位族显式 400（仅固定 4 类）")
    void ac13_invalidJobFamily_mappedToBadRequest() throws Exception {
        doThrow(new ApiException(ErrorCode.PARAM_INVALID, "岗位族非法"))
                .when(jobFamilyService).correct(anyLong(), any());

        mockMvc.perform(put("/api/v1/data/records/9/job-family")
                        .contentType("application/json")
                        .content("{\"jobFamily\":\"未知\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }

    @Test
    @DisplayName("AC-13 岗位族人工校正：岗位记录不存在显式 404")
    void ac13_missingRecord_mappedToNotFound() throws Exception {
        doThrow(new ApiException(ErrorCode.NOT_FOUND, "岗位记录不存在: 9"))
                .when(jobFamilyService).correct(anyLong(), any());

        mockMvc.perform(put("/api/v1/data/records/9/job-family")
                        .contentType("application/json")
                        .content("{\"jobFamily\":\"TEST_OPS\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("INV-04 AI 协同标记/软数智云标记无写 API：请求经网关转发后服务无对应 handler（404）")
    void inv04_noWriteApiForAiCollabOrSoftDigitalCloud() throws Exception {
        MockMvc noHandlerMockMvc = MockMvcBuilders
                .standaloneSetup(new JobFamilyController(jobFamilyService))
                .build();

        noHandlerMockMvc.perform(put("/api/v1/data/records/9/ai-collab")
                        .contentType("application/json")
                        .content("{\"aiCollabType\":\"AI_APP_DEV\"}"))
                .andExpect(status().isNotFound());
        noHandlerMockMvc.perform(put("/api/v1/data/records/9/ai-collab-type")
                        .contentType("application/json")
                        .content("{\"aiCollabType\":\"AI_TEST_OPS\"}"))
                .andExpect(status().isNotFound());
        noHandlerMockMvc.perform(put("/api/v1/data/records/9/soft-digital-cloud")
                        .contentType("application/json")
                        .content("{\"softDigitalCloudFlag\":1}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("INV-04 服务层无 AI 协同/软数智云人工写方法（双重隔离，仅 AI 打标回写）")
    void inv04_serviceLayerHasNoManualWriteMethod() {
        List<Class<?>> webFacingServices =
                List.of(JobFamilyService.class, DataQualityService.class, ManualRecordService.class);
        for (Class<?> service : webFacingServices) {
            for (Method method : service.getDeclaredMethods()) {
                String signature = (method.getName() + " " + method.getReturnType().getName())
                        .toLowerCase(Locale.ROOT);
                assertThat(signature)
                        .as("%s 不得暴露 AI 协同/软数智云人工写方法", service.getSimpleName())
                        .doesNotContain("aicollab", "softdigitalcloud");
            }
        }
    }
}
