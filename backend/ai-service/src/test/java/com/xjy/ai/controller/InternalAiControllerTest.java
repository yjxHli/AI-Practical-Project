package com.xjy.ai.controller;

import com.xjy.ai.client.ModelHttpClient;
import com.xjy.ai.model.AnnualConclusionVO;
import com.xjy.ai.mq.TaggingModelClient;
import com.xjy.ai.service.AnnualConclusionAiService;
import com.xjy.ai.service.ModelRouteService;
import com.xjy.ai.service.PredictYearsService;
import com.xjy.ai.service.PreMappingService;
import com.xjy.ai.service.QuotaGuard;
import com.xjy.ai.service.SuggestionEstimateService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T078：ai-service 预映射内部接口契约测试。
 * Implements: plan.md#3.2 /internal/ai/pre-mapping；spec.md#REQ-04、AC-77、UH-04。
 */
class InternalAiControllerTest {

    private MockMvc mockMvc;

    private final ModelRouteService modelRouteService = mock(ModelRouteService.class);
    private final ModelHttpClient modelHttpClient = mock(ModelHttpClient.class);
    private final AnnualConclusionAiService annualConclusionAiService =
            mock(AnnualConclusionAiService.class);

    @BeforeEach
    void setUp() {
        when(modelRouteService.selectModel()).thenReturn(1L);
        mockMvc = MockMvcBuilders.standaloneSetup(new InternalAiController(
                        new PreMappingService(modelRouteService, modelHttpClient, mock(QuotaGuard.class)),
                        mock(com.xjy.ai.service.PredictionAiService.class),
                        mock(PredictYearsService.class), new SuggestionEstimateService(),
                        mock(com.xjy.ai.service.ImportAnalysisAiService.class),
                        mock(com.xjy.ai.service.SkillTagMappingService.class),
                        annualConclusionAiService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("REQ-59 年度关键结论接口：返回结论/支撑指标/跳转引用")
    void req59_annualConclusions() throws Exception {
        when(annualConclusionAiService.generate(any())).thenReturn(List.of(
                new AnnualConclusionVO("建议执行率稳步提升", "建议执行率 75.0%（3/4）", "/suggestions")));

        mockMvc.perform(post("/internal/ai/annual-conclusions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"year\":2026,\"dataSummary\":\"年度=2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].conclusion").value("建议执行率稳步提升"))
                .andExpect(jsonPath("$[0].supportMetric").value("建议执行率 75.0%（3/4）"))
                .andExpect(jsonPath("$[0].jumpRef").value("/suggestions"));
    }

    @Test
    @DisplayName("AC-77 预映射接口：字典命中返回精确映射，未命中由大模型语义映射；无法匹配显式待映射")
    void ac77_preMapping_returnsStandardContract() throws Exception {
        when(modelHttpClient.mapFields(anyLong(), anyList(), anyList(), anyMap()))
                .thenReturn(new TaggingModelClient.CallResult<>(List.of(
                        new ModelHttpClient.FieldMappingSuggestion("未知列", null, 0.0, "无匹配")),
                        10L));

        mockMvc.perform(post("/internal/ai/pre-mapping")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"headers\":[\"行业\",\"未知列\"],\"firstRow\":[\"互联网\",\"x\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mappingField").value("行业"))
                .andExpect(jsonPath("$[0].databseFieldKey").value("industry"))
                .andExpect(jsonPath("$[0].databseFieldValue").value("互联网"))
                .andExpect(jsonPath("$[0].matchType").value("精确匹配"))
                .andExpect(jsonPath("$[0].level").value("100%"))
                .andExpect(jsonPath("$[0].status").value("已映射"))
                .andExpect(jsonPath("$[1].mappingField").value("未知列"))
                .andExpect(jsonPath("$[1].matchType").value("无匹配"))
                .andExpect(jsonPath("$[1].status").value("待映射"));
    }

    @Test
    @DisplayName("UH-04 预映射不可用：显式 503，不返回空集合蒙混")
    void uh04_preMappingUnavailable_returns503() throws Exception {
        PreMappingService failing = mock(PreMappingService.class);
        when(failing.preMapping(any(), any()))
                .thenThrow(new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "预映射模型不可用"));
        MockMvc failingMvc = MockMvcBuilders.standaloneSetup(new InternalAiController(failing,
                        mock(com.xjy.ai.service.PredictionAiService.class),
                        mock(PredictYearsService.class), new SuggestionEstimateService(),
                        mock(com.xjy.ai.service.ImportAnalysisAiService.class),
                        mock(com.xjy.ai.service.SkillTagMappingService.class),
                        annualConclusionAiService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        failingMvc.perform(post("/internal/ai/pre-mapping")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"headers\":[\"行业\"],\"firstRow\":[\"互联网\"]}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("预映射模型不可用"));
    }

    @Test
    @DisplayName("AC-77 未命中字段：大模型语义映射返回目标字段与置信度")
    void ac77_unmatchedHeader_mappedByModel() throws Exception {
        when(modelHttpClient.mapFields(anyLong(), anyList(), anyList(), anyMap()))
                .thenReturn(new TaggingModelClient.CallResult<>(List.of(
                        new ModelHttpClient.FieldMappingSuggestion("工作城市", "workLocation",
                                92.0, "语义相近")), 10L));

        mockMvc.perform(post("/internal/ai/pre-mapping")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"headers\":[\"工作城市\"],\"firstRow\":[\"南京\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mappingField").value("工作城市"))
                .andExpect(jsonPath("$[0].databseFieldKey").value("workLocation"))
                .andExpect(jsonPath("$[0].matchType").value("语义匹配"))
                .andExpect(jsonPath("$[0].level").value("92%"))
                .andExpect(jsonPath("$[0].status").value("已映射"));
    }

    @Test
    @DisplayName("REQ-04 空表头：显式 400，不返回空数组")
    void req04_emptyHeaders_rejected() throws Exception {
        mockMvc.perform(post("/internal/ai/pre-mapping")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"headers\":[],\"firstRow\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }
}
