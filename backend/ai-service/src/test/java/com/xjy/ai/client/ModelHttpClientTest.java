package com.xjy.ai.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.model.AppliedModelConfig;
import com.xjy.ai.mq.TaggingModelClient;
import com.xjy.ai.service.ModelRuntimeRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * AI 外部调用失败处理测试（T119）。
 * Implements: spec.md#REQ-10、AC-12、INV-07；plan.md#4.1。
 */
class ModelHttpClientTest {

    private static final long MODEL_ID = 1L;
    private static final String BASE_URL = "https://model.example/api/complete";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private RestTemplate restTemplate;
    private MockRestServiceServer server;
    private ModelRuntimeRegistry registry;
    private ModelHttpClient client;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        registry = new ModelRuntimeRegistry();
        registry.register(new AppliedModelConfig(MODEL_ID, BASE_URL, "secret-key", null, "LOCAL"));
        client = new ModelHttpClient(restTemplate, registry, objectMapper);
    }

    @Test
    @DisplayName("REQ-67 API 模式：按 OpenAI 兼容 /chat/completions 调用并解析 choices/usage")
    void req67_apiModel_usesChatCompletionsContract() throws Exception {
        long apiModelId = 9L;
        registry.register(new AppliedModelConfig(apiModelId, "https://api.deepseek.com/",
                "api-key", "deepseek-chat", "API"));
        String skillJson = objectMapper.writeValueAsString(Map.of(
                "skills", List.of(Map.of("name", "Java", "evidence", "负责后端开发",
                        "aiSignal", 0)),
                "tools", List.of(Map.of("name", "Git", "evidence", "使用 Git 协作",
                        "aiSignal", 0)),
                "engineeringAbilities", List.of(), "confidence", "90%"));
        String apiResponse = objectMapper.writeValueAsString(Map.of(
                "choices", List.of(Map.of("message", Map.of(
                        "content", "```json\n" + skillJson + "\n```"))),
                "usage", Map.of("total_tokens", 42)));
        server.expect(requestTo("https://api.deepseek.com/chat/completions"))
                .andExpect(header("Authorization", "Bearer api-key"))
                .andExpect(jsonPath("$.model").value("deepseek-chat"))
                .andRespond(withSuccess(apiResponse, MediaType.APPLICATION_JSON));

        TaggingModelClient.CallResult<TaggingModelClient.SkillExtraction> result =
                client.extractSkillTags(apiModelId, "Java 开发工程师", "负责后端开发");

        server.verify();
        assertThat(result.tokenUsage()).isEqualTo(42L);
        assertThat(result.value().skills()).extracting(TaggingModelClient.SkillTag::name)
                .containsExactly("Java");
        assertThat(result.value().confidence()).isEqualTo("90%");
    }

    @Test
    @DisplayName("AC-12 模型正常返回：解析三类标签与 token 用量，携带 Bearer Key")
    void ac12_successfulInvocation_returnsStructuredResult() throws Exception {
        String skillJson = objectMapper.writeValueAsString(Map.of(
                "skills", List.of(Map.of("name", "Java", "evidence", "负责后端开发",
                        "aiSignal", 0)),
                "tools", List.of(Map.of("name", "Git", "evidence", "使用 Git 协作",
                        "aiSignal", 0)),
                "engineeringAbilities", List.of(Map.of("name", "代码评审",
                        "evidence", "参与代码评审", "aiSignal", 0)),
                "confidence", "90%"));
        server.expect(requestTo(BASE_URL))
                .andExpect(header("Authorization", "Bearer secret-key"))
                .andRespond(withSuccess(envelope(skillJson, 88L), MediaType.APPLICATION_JSON));

        TaggingModelClient.CallResult<TaggingModelClient.SkillExtraction> result =
                client.extractSkillTags(MODEL_ID, "Java 开发工程师", "负责后端开发");

        server.verify();
        assertThat(result.tokenUsage()).isEqualTo(88L);
        assertThat(result.value().skills()).extracting(TaggingModelClient.SkillTag::name)
                .containsExactly("Java");
        assertThat(result.value().skills().get(0).evidence()).isEqualTo("负责后端开发");
        assertThat(result.value().skills().get(0).aiSignal()).isZero();
        assertThat(result.value().tools()).extracting(TaggingModelClient.SkillTag::name)
                .containsExactly("Git");
        assertThat(result.value().engineeringAbilities())
                .extracting(TaggingModelClient.SkillTag::name).containsExactly("代码评审");
        assertThat(result.value().confidence()).isEqualTo("90%");
    }

    @Test
    @DisplayName("AC-12 调用超时：显式失败（MODEL_TIMEOUT），可重新发起")
    void ac12_timeout_explicitFailureAndRetryable() throws Exception {
        server.expect(requestTo(BASE_URL))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));
        assertThatThrownBy(() -> client.extractSkillTags(MODEL_ID, "Java 开发工程师", "JD"))
                .isInstanceOf(ModelCallException.class)
                .hasMessageContaining("modelId=" + MODEL_ID)
                .satisfies(ex -> assertThat(((ModelCallException) ex).getErrorCode())
                        .isEqualTo(ModelCallException.CODE_TIMEOUT));

        String skillJson = objectMapper.writeValueAsString(Map.of(
                "skills", List.of(Map.of("name", "Java", "evidence", "负责后端开发",
                        "aiSignal", 0)),
                "tools", List.of(), "engineeringAbilities",
                List.of(Map.of("name", "代码评审", "evidence", "参与代码评审", "aiSignal", 0)),
                "confidence", "80%"));
        server.reset();
        server.expect(requestTo(BASE_URL))
                .andRespond(withSuccess(envelope(skillJson, 10L), MediaType.APPLICATION_JSON));

        TaggingModelClient.CallResult<TaggingModelClient.SkillExtraction> retried =
                client.extractSkillTags(MODEL_ID, "Java 开发工程师", "JD");

        server.verify();
        assertThat(retried.value().skills()).extracting(TaggingModelClient.SkillTag::name)
                .containsExactly("Java");
    }

    @Test
    @DisplayName("AC-12 模型服务不可用：显式失败（MODEL_UNAVAILABLE），不产出结果")
    void ac12_unavailable_explicitFailure() {
        server.expect(requestTo(BASE_URL))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> client.extractSkillTags(MODEL_ID, "Java 开发工程师", "JD"))
                .isInstanceOf(ModelCallException.class)
                .satisfies(ex -> assertThat(((ModelCallException) ex).getErrorCode())
                        .isEqualTo(ModelCallException.CODE_UNAVAILABLE));
    }

    @Test
    @DisplayName("AC-12 模型返回空结果：显式失败（MODEL_INVALID_RESPONSE），禁止空结果即成功")
    void ac12_blankOutput_explicitFailure() throws Exception {
        server.expect(requestTo(BASE_URL))
                .andRespond(withSuccess(envelope("", 1L), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.extractSkillTags(MODEL_ID, "Java 开发工程师", "JD"))
                .isInstanceOf(ModelCallException.class)
                .hasMessageContaining("模型返回空结果")
                .satisfies(ex -> assertThat(((ModelCallException) ex).getErrorCode())
                        .isEqualTo(ModelCallException.CODE_INVALID_RESPONSE));
    }

    @Test
    @DisplayName("AC-12 模型输出非合法 JSON：显式失败（MODEL_INVALID_RESPONSE）")
    void ac12_malformedOutput_explicitFailure() throws Exception {
        server.expect(requestTo(BASE_URL))
                .andRespond(withSuccess(envelope("not-json", 1L), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.extractSkillTags(MODEL_ID, "Java 开发工程师", "JD"))
                .isInstanceOf(ModelCallException.class)
                .hasMessageContaining("不是合法 JSON")
                .satisfies(ex -> assertThat(((ModelCallException) ex).getErrorCode())
                        .isEqualTo(ModelCallException.CODE_INVALID_RESPONSE));
    }

    @Test
    @DisplayName("AC-12 模型输出缺少必填字段：显式失败，不把缺失 aiFlag 当作 0")
    void ac12_missingRequiredField_explicitFailure() throws Exception {
        server.expect(requestTo(BASE_URL))
                .andRespond(withSuccess(envelope(objectMapper.writeValueAsString(Map.of()), 1L),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.tagSoftDigitalCloud(MODEL_ID, 10L, "南京云创"))
                .isInstanceOf(ModelCallException.class)
                .hasMessageContaining("缺少 aiFlag")
                .satisfies(ex -> assertThat(((ModelCallException) ex).getErrorCode())
                        .isEqualTo(ModelCallException.CODE_INVALID_RESPONSE));
    }

    @Test
    @DisplayName("AC-12 失败后可重新发起：同一客户端再次调用成功")
    void ac12_afterFailure_canRetrySuccessfully() throws Exception {
        String skillJson = objectMapper.writeValueAsString(Map.of(
                "skills", List.of(Map.of("name", "Java", "evidence", "负责后端开发",
                        "aiSignal", 0)),
                "tools", List.of(Map.of("name", "Git", "evidence", "使用 Git 协作",
                        "aiSignal", 0)),
                "engineeringAbilities", List.of(), "confidence", "70%"));
        server.expect(requestTo(BASE_URL))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        server.expect(requestTo(BASE_URL))
                .andRespond(withSuccess(envelope(skillJson, 20L), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.extractSkillTags(MODEL_ID, "Java 开发工程师", "JD"))
                .isInstanceOf(ModelCallException.class);

        TaggingModelClient.CallResult<TaggingModelClient.SkillExtraction> result =
                client.extractSkillTags(MODEL_ID, "Java 开发工程师", "JD");

        server.verify();
        assertThat(result.value().skills()).extracting(TaggingModelClient.SkillTag::name)
                .containsExactly("Java");
    }

    @Test
    @DisplayName("REQ-10 模型未生效/缺少调用地址：显式失败（MODEL_NOT_APPLIED），不发起调用")
    void req10_modelNotApplied_explicitFailure() {
        assertThatThrownBy(() -> client.extractSkillTags(2L, "Java 开发工程师", "JD"))
                .isInstanceOf(ModelCallException.class)
                .hasMessageContaining("模型未生效")
                .satisfies(ex -> assertThat(((ModelCallException) ex).getErrorCode())
                        .isEqualTo(ModelCallException.CODE_NOT_APPLIED));
        server.verify();
    }

    @Test
    @DisplayName("REQ-06 导入自动分析：解析大模型返回的新兴技能/置信度/技能热度变化")
    void req06_analyzeImportData_parsesStructuredResult() throws Exception {
        long apiModelId = 10L;
        registry.register(new AppliedModelConfig(apiModelId, "https://api.deepseek.com/",
                "api-key", "deepseek-chat", "API"));
        String analysisJson = objectMapper.writeValueAsString(Map.of(
                "summary", "技能需求向 AI 工程集中",
                "emergingSkills", List.of("Agent", "RAG"),
                "matchedSkillPoints", List.of(Map.of("pointName", "Java 后端开发",
                        "courseName", "软件工程", "evidence", "岗位要求 Java、Spring Boot")),
                "confidencePct", 94.6,
                "confidenceBenchmarkGapPp", 3.1,
                "skillChanges", List.of(Map.of("skillName", "大模型应用开发", "growthPct", 18.6)),
                "jobStandardizationDetail", "岗位收敛为 3 类岗位族",
                "skillExtractionDetail", "抽取 326 个技能标签",
                "heatAnalysisDetail", "大模型应用开发热度上升 18.6%",
                "trendPredictionDetail", "下季度 AI 应用开发需求继续上升"));
        String apiResponse = objectMapper.writeValueAsString(Map.of(
                "choices", List.of(Map.of("message", Map.of("content", analysisJson))),
                "usage", Map.of("total_tokens", 128)));
        server.expect(requestTo("https://api.deepseek.com/chat/completions"))
                .andExpect(header("Authorization", "Bearer api-key"))
                .andRespond(withSuccess(apiResponse, MediaType.APPLICATION_JSON));

        TaggingModelClient.CallResult<com.xjy.ai.model.ImportAnalysisResultVO> result =
                client.analyzeImportData(apiModelId, "有效记录=321376, 技能标签=326");

        server.verify();
        assertThat(result.tokenUsage()).isEqualTo(128L);
        assertThat(result.value().emergingSkills()).containsExactly("Agent", "RAG");
        assertThat(result.value().matchedSkillPoints()).extracting(
                        com.xjy.ai.model.ImportAnalysisResultVO.MatchedSkillPoint::pointName)
                .containsExactly("Java 后端开发");
        assertThat(result.value().confidencePct()).isEqualTo(94.6);
        assertThat(result.value().confidenceBenchmarkGapPp()).isEqualTo(3.1);
        assertThat(result.value().skillChanges()).extracting(
                        com.xjy.ai.model.ImportAnalysisResultVO.SkillHeatChange::skillName)
                .containsExactly("大模型应用开发");
        assertThat(result.value().jobStandardizationDetail()).isEqualTo("岗位收敛为 3 类岗位族");
        assertThat(result.value().skillExtractionDetail()).isEqualTo("抽取 326 个技能标签");
        assertThat(result.value().heatAnalysisDetail()).isEqualTo("大模型应用开发热度上升 18.6%");
        assertThat(result.value().trendPredictionDetail()).isEqualTo("下季度 AI 应用开发需求继续上升");
        assertThat(result.value().modelVersion()).isEqualTo("deepseek-chat");
    }

    @Test
    @DisplayName("REQ-32 看板洞察：模型输出不含导入四阶段结论时仍可解析，四阶段字段留空")
    void req32_analyzeOverviewData_acceptsResultWithoutStageDetails() throws Exception {
        long apiModelId = 11L;
        registry.register(new AppliedModelConfig(apiModelId, "https://api.deepseek.com/",
                "api-key", "deepseek-chat", "API"));
        String analysisJson = objectMapper.writeValueAsString(Map.of(
                "summary", "AI 工程岗位需求持续上升",
                "emergingSkills", List.of("Agent"),
                "confidencePct", 91.2,
                "confidenceBenchmarkGapPp", 2.4,
                "skillChanges", List.of(Map.of("skillName", "大模型应用开发", "growthPct", 18.6))));
        String apiResponse = objectMapper.writeValueAsString(Map.of(
                "choices", List.of(Map.of("message", Map.of("content", analysisJson))),
                "usage", Map.of("total_tokens", 64)));
        server.expect(requestTo("https://api.deepseek.com/chat/completions"))
                .andRespond(withSuccess(apiResponse, MediaType.APPLICATION_JSON));

        TaggingModelClient.CallResult<com.xjy.ai.model.ImportAnalysisResultVO> result =
                client.analyzeOverviewData(apiModelId, "周期=2026Q3, 有效岗位=1200");

        server.verify();
        assertThat(result.tokenUsage()).isEqualTo(64L);
        assertThat(result.value().summary()).isEqualTo("AI 工程岗位需求持续上升");
        assertThat(result.value().emergingSkills()).containsExactly("Agent");
        assertThat(result.value().confidencePct()).isEqualTo(91.2);
        assertThat(result.value().skillChanges()).extracting(
                        com.xjy.ai.model.ImportAnalysisResultVO.SkillHeatChange::skillName)
                .containsExactly("大模型应用开发");
        assertThat(result.value().jobStandardizationDetail()).isNull();
        assertThat(result.value().skillExtractionDetail()).isNull();
        assertThat(result.value().heatAnalysisDetail()).isNull();
        assertThat(result.value().trendPredictionDetail()).isNull();
    }

    @Test
    @DisplayName("REQ-06 导入分析：四阶段结论缺失仍显式失败，不与看板洞察口径混用")
    void req06_analyzeImportData_missingStageDetail_explicitFailure() throws Exception {
        long apiModelId = 12L;
        registry.register(new AppliedModelConfig(apiModelId, "https://api.deepseek.com/",
                "api-key", "deepseek-chat", "API"));
        String analysisJson = objectMapper.writeValueAsString(Map.of(
                "summary", "技能需求向 AI 工程集中",
                "emergingSkills", List.of("Agent"),
                "confidencePct", 94.6,
                "skillChanges", List.of(Map.of("skillName", "大模型应用开发", "growthPct", 18.6))));
        String apiResponse = objectMapper.writeValueAsString(Map.of(
                "choices", List.of(Map.of("message", Map.of("content", analysisJson)))));
        server.expect(requestTo("https://api.deepseek.com/chat/completions"))
                .andRespond(withSuccess(apiResponse, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.analyzeImportData(apiModelId, "有效记录=100"))
                .isInstanceOf(ModelCallException.class)
                .hasMessageContaining("jobStandardizationDetail 缺失")
                .satisfies(ex -> assertThat(((ModelCallException) ex).getErrorCode())
                        .isEqualTo(ModelCallException.CODE_INVALID_RESPONSE));
    }

    @Test
    @DisplayName("REQ-59 年度关键结论：解析结论/支撑指标/跳转引用与 token 用量")
    void req59_annualConclusions_parsesList() throws Exception {
        String conclusionsJson = objectMapper.writeValueAsString(Map.of(
                "conclusions", List.of(
                        Map.of("conclusion", "建议执行率稳步提升",
                                "supportMetric", "建议执行率 75.0%（3/4）",
                                "jumpRef", "/suggestions"),
                        Map.of("conclusion", "技能结构向 AI 倾斜",
                                "supportMetric", "Java 热度 90.0",
                                "jumpRef", "/analysis"))));
        server.expect(requestTo(BASE_URL))
                .andRespond(withSuccess(envelope(conclusionsJson, 55L), MediaType.APPLICATION_JSON));

        TaggingModelClient.CallResult<List<ModelHttpClient.AnnualConclusion>> result =
                client.generateAnnualConclusions(MODEL_ID, "年度=2026");

        server.verify();
        assertThat(result.tokenUsage()).isEqualTo(55L);
        assertThat(result.value()).extracting(ModelHttpClient.AnnualConclusion::conclusion)
                .containsExactly("建议执行率稳步提升", "技能结构向 AI 倾斜");
        assertThat(result.value().get(0).supportMetric()).isEqualTo("建议执行率 75.0%（3/4）");
        assertThat(result.value().get(0).jumpRef()).isEqualTo("/suggestions");
    }

    @Test
    @DisplayName("REQ-59 年度关键结论：conclusions 为空时显式失败")
    void req59_annualConclusions_emptyFails() throws Exception {
        String emptyJson = objectMapper.writeValueAsString(Map.of("conclusions", List.of()));
        server.expect(requestTo(BASE_URL))
                .andRespond(withSuccess(envelope(emptyJson, 1L), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.generateAnnualConclusions(MODEL_ID, "年度=2026"))
                .isInstanceOf(ModelCallException.class)
                .hasMessageContaining("conclusions 为空")
                .satisfies(ex -> assertThat(((ModelCallException) ex).getErrorCode())
                        .isEqualTo(ModelCallException.CODE_INVALID_RESPONSE));
    }

    private String envelope(String output, long tokenUsage) throws Exception {
        return objectMapper.writeValueAsString(Map.of("output", output, "tokenUsage", tokenUsage));
    }
}
