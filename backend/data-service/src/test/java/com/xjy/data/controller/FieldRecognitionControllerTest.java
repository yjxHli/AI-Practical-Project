package com.xjy.data.controller;

import com.xjy.data.model.FieldRecognitionVO;
import com.xjy.data.service.FieldRecognitionService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T094：字段识别说明接口契约测试。
 * Implements: spec.md#REQ-71、AC-82、ASM-17；plan.md#3.2 /imports/field-recognition、FieldRecognitionVO。
 */
class FieldRecognitionControllerTest {

    private FieldRecognitionService fieldRecognitionService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        fieldRecognitionService = mock(FieldRecognitionService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new FieldRecognitionController(fieldRecognitionService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-82 字段识别说明：返回岗位名称识别、技能实体抽取、城市标准化三个识别率")
    void ac82_threeRecognitionRates() throws Exception {
        when(fieldRecognitionService.recognition()).thenReturn(new FieldRecognitionVO(
                100.0, 60.0, 90.0, List.of()));

        mockMvc.perform(get("/api/v1/imports/field-recognition"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.jobNameRecognitionRate").value(100.0))
                .andExpect(jsonPath("$.data.skillExtractionRate").value(60.0))
                .andExpect(jsonPath("$.data.cityStandardizationRate").value(90.0));
    }

    @Test
    @DisplayName("AC-82 高风险字段显式提示人工确认")
    void ac82_highRiskFieldPrompt() throws Exception {
        when(fieldRecognitionService.recognition()).thenReturn(new FieldRecognitionVO(
                100.0, 60.0, 90.0, List.of(new FieldRecognitionVO.HighRiskField(
                        "技能实体抽取", 60.0, "识别率低于 90%，请在字段映射确认环节人工确认"))));

        mockMvc.perform(get("/api/v1/imports/field-recognition"))
                .andExpect(jsonPath("$.data.highRiskFields.length()").value(1))
                .andExpect(jsonPath("$.data.highRiskFields[0].fieldName").value("技能实体抽取"))
                .andExpect(jsonPath("$.data.highRiskFields[0].recognitionRate").value(60.0))
                .andExpect(jsonPath("$.data.highRiskFields[0].advice")
                        .value(org.hamcrest.Matchers.containsString("人工确认")));
    }
}
