package com.xjy.ai.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.model.AppliedModelConfig;
import com.xjy.ai.model.ImportAnalysisResultVO;
import com.xjy.ai.model.SkillTagMappingRequest;
import com.xjy.ai.mq.TaggingModelClient;
import com.xjy.ai.service.ModelRuntimeRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 外部大模型 HTTP 调用（RestTemplate）：按已生效模型配置（baseUrl/apiKey）发起调用，
 * 封装连接/读取超时；超时、服务不可用、空/非法输出均显式失败（可重试），不伪造结果。
 * 提示词在代码层配置（spec §9），无界面维护。
 * Implements: spec.md#REQ-10、AC-12、INV-07；plan.md#1.4 AD-03、plan.md#4.1；spec.md#9 提示词。
 */
@Component
public class ModelHttpClient implements TaggingModelClient {

    static final int CONNECT_TIMEOUT_MILLIS = 3_000;
    /** 技能抽取实测可达 20s+，读超时放宽到 60s，避免正常长响应被误判为超时。 */
    static final int READ_TIMEOUT_MILLIS = 60_000;

    private static final String SKILL_PROMPT = "你是岗位技能抽取器。从岗位文本抽取技能、工具、工程能力"
            + "三类标签，每个标签必须包含：name（标签名，保留 JD 原文表述）、"
            + "evidence（支撑该标签的 JD 原文片段，50 字以内）、"
            + "aiSignal（该标签是否与 AI/大模型/机器学习相关，仅 0 或 1）。"
            + "只抽取可验证的技术技能、工具与工程能力；不要抽取沟通能力、团队合作、抗压能力、"
            + "责任心、学习能力、英语水平、出差要求、学历等非技术项。"
            + "工具名使用行业通用写法（如 MySQL、Spring Boot、HBase、Kafka），不要输出无意义符号。"
            + "只输出 JSON："
            + "{\"skills\":[{\"name\":\"\",\"evidence\":\"\",\"aiSignal\":0}],"
            + "\"tools\":[],\"engineeringAbilities\":[],\"confidence\":\"0%\"}，"
            + "不得输出 JSON 之外的内容。";
    private static final String SKILL_BATCH_PROMPT = "你是岗位技能抽取器。输入包含多条岗位，"
            + "每条以 id 标识，含岗位名称和岗位描述。为每条岗位抽取技能、工具、工程能力三类标签，"
            + "每个标签必须包含 name（保留 JD 原文表述）、evidence（50 字以内原文依据）、"
            + "aiSignal（是否与 AI/大模型/机器学习相关，仅 0 或 1）。"
            + "只抽取可验证的技术技能、工具与工程能力；不要抽取沟通、团队合作、抗压、责任心、"
            + "学习能力、英语、出差、学历等非技术项。工具名使用行业通用写法。"
            + "只输出 JSON：{\"results\":[{\"id\":1,\"skills\":[{\"name\":\"\",\"evidence\":\"\","
            + "\"aiSignal\":0}],\"tools\":[],\"engineeringAbilities\":[],\"confidence\":\"0%\"}]}。"
            + "results 必须覆盖所有输入 id，不得输出 JSON 之外的内容。";
    private static final String AI_COLLAB_PROMPT = "判断岗位是否属于 AI 协同岗位。子类只能是 "
            + "AI_APP_DEV（AI 应用开发）或 AI_TEST_OPS（AI 测试运维）；非协同岗位 subtype 为 null。"
            + "只输出 JSON：{\"aiCollab\":false,\"subtype\":null}，不得输出 JSON 之外的内容。";
    private static final String SOFT_CLOUD_PROMPT = "判断企业是否为软数智云企业（主营业务涉及软件、"
            + "数据、智能、云计算）。只输出 JSON：{\"aiFlag\":0}，aiFlag 仅允许 0 或 1，"
            + "不得输出 JSON 之外的内容。";
    private static final String JOB_FAMILY_PROMPT = "将岗位归入且仅归入以下岗位族编码之一："
            + "SOFTWARE_RD（软件研发）、DATA_AI（数据与 AI）、TEST_OPS（测试运维）、"
            + "PRODUCT_DESIGN（产品设计）；不符合任何一类时 jobFamily 为 null。"
            + "只输出 JSON：{\"jobFamily\":null}，不得输出 JSON 之外的内容。";
    private static final String IMPORT_ANALYSIS_PROMPT = "你是招聘数据技能分析师。输入包含本批次统计、最多 50 条"
            + "真实岗位样本（岗位名称、城市、薪资、岗位族、原始技能要求、岗位描述摘要），"
            + "以及课程已有知识技能点（课程/模块/技能点名称/关联技能标签）。"
            + "必须基于样本内容与统计做真实分析，不得编造样本中不存在的技能。输出："
            + "summary（80 字以内中文结论）；"
            + "matchedSkillPoints（从给定课程技能点中挑选本批次岗位实际涉及的技能点，最多 10 个；"
            + "pointName 必须原样使用给定技能点名称，courseName 使用给定课程名，"
            + "evidence 用 30 字以内说明命中的岗位或技能标签）；"
            + "emergingSkills（本批次岗位中出现、但不在给定课程技能点及其关联标签覆盖范围内的新兴技能，"
            + "最多 6 个，必须来自样本技能要求/岗位描述或 topSkills）；"
            + "confidencePct（0~100 的分析置信度，保留 1 位小数）；"
            + "confidenceBenchmarkGapPp（相对历史基准的百分点差值，保留 1 位小数）；"
            + "skillChanges（从 topSkills 中挑选最多 4 个技能，给出相对上期的热度增长率 growthPct，"
            + "百分比数值，保留 1 位小数）；"
            + "jobStandardizationDetail（60 字以内：归纳样本岗位对应的标准岗位类别及覆盖情况）；"
            + "skillExtractionDetail（60 字以内：总结样本技能/工具/工程能力的抽取特点）；"
            + "heatAnalysisDetail（60 字以内：结合热门技能频次与增长给出热度判断）；"
            + "trendPredictionDetail（60 字以内：给出岗位/技能需求趋势方向与幅度判断）。只输出 JSON："
            + "{\"summary\":\"\",\"matchedSkillPoints\":[{\"pointName\":\"\",\"courseName\":\"\","
            + "\"evidence\":\"\"}],\"emergingSkills\":[],\"confidencePct\":0.0,"
            + "\"confidenceBenchmarkGapPp\":0.0,"
            + "\"skillChanges\":[{\"skillName\":\"\",\"growthPct\":0.0}],"
            + "\"jobStandardizationDetail\":\"\",\"skillExtractionDetail\":\"\","
            + "\"heatAnalysisDetail\":\"\",\"trendPredictionDetail\":\"\"}，"
            + "不得输出 JSON 之外的内容。";
    private static final String DEMAND_PREDICTION_PROMPT = "你是人才需求预测模型。输入包含历史月度有效职位需求序列、"
            + "预测周期（QUARTER=下一季度 / YEAR=下一年）与区域/行业/岗位族筛选条件。"
            + "请结合序列趋势与筛选语境预测下一季度或下一年度的月均岗位需求，并输出 JSON："
            + "{\"predictedValue\":0.0,\"trendDirection\":\"升|降|平\",\"growthHint\":\"\","
            + "\"confidencePct\":0.0}。predictedValue 必须为非负数；trendDirection 仅允许 升/降/平；"
            + "growthHint 用 40 字以内中文说明预测依据，不得编造输入中不存在的筛选条件。只输出 JSON。";
    private static final String FIELD_MAPPING_PROMPT = "你是招聘数据字段映射器。根据给定的标准字段字典"
            + "（字段键→中文名）把文件表头映射到标准字段键。只输出 JSON："
            + "{\"mappings\":[{\"header\":\"\",\"targetField\":\"\",\"confidencePct\":0.0,"
            + "\"reason\":\"\"}]}。targetField 必须是给定字典中的字段键，无法匹配时为 null；"
            + "confidencePct 为 0~100 的置信度；reason 用 20 字以内说明判断依据；不得输出 JSON 之外的内容。";
    private static final String SKILL_TAG_MAPPING_PROMPT = "你是岗位技能标签标准化映射器。输入包含待映射的"
            + "原始技能标签（tagName、tagType、原文）与标准技能标签候选（id、tagName、tagCode、tagType）。"
            + "为每个原始标签选择语义最接近的标准标签：仅当语义明确等价或高度相近时给出映射，"
            + "否则 standardTagId 为 null，交由人工校正。standardTagId 只能使用候选中出现的 id，不得编造。"
            + "confidence 为 0~1 的置信度（保留 2 位小数）；reason 用 20 字以内中文说明依据。"
            + "必须覆盖所有输入 tagName。只输出 JSON："
            + "{\"mappings\":[{\"tagName\":\"\",\"standardTagId\":null,\"confidence\":0.0,"
            + "\"reason\":\"\"}]}，不得输出 JSON 之外的内容。";
    private static final String OVERVIEW_ANALYSIS_PROMPT = "你是招聘数据技能分析师。根据给定的岗位与技能统计"
            + "（有效岗位数、技能标签数、新增技能数、热门技能的热度指数与同比增速），输出结构化洞察："
            + "summary（80 字以内中文结论）；emergingSkills（从 topSkills 中挑选最多 4 个需求增长最快、"
            + "课程供给可能不足的新兴技能，必须原样使用给定名称）；confidencePct（0~100 的分析置信度，"
            + "保留 1 位小数）；confidenceBenchmarkGapPp（相对历史基准的百分点差值，保留 1 位小数）；"
            + "skillChanges（从 topSkills 中挑选最多 4 个技能，给出热度增长率 growthPct，百分比数值，"
            + "优先采用给定同比增速，缺失时可结合频次估计）。只输出 JSON："
            + "{\"summary\":\"\",\"emergingSkills\":[],\"confidencePct\":0.0,"
            + "\"confidenceBenchmarkGapPp\":0.0,"
            + "\"skillChanges\":[{\"skillName\":\"\",\"growthPct\":0.0}]}，"
            + "不得输出 JSON 之外的内容。";

    private static final String ANNUAL_CONCLUSION_PROMPT = "你是职业教育年度建设分析专家。"
            + "根据给定的年度统计、成果台账、岗位需求 Top5 与技能热度 Top5，生成 3~5 条年度关键结论。"
            + "每条必须包含：conclusion（40 字以内中文判断，必须基于输入数据，不得编造）；"
            + "supportMetric（支撑指标，如“建议执行率 75.0%（3/4）”，必须引用输入中的真实数值）；"
            + "jumpRef（查看分析依据的跳转路径，只能取 /analysis、/reports、/suggestions、/courses 之一）。"
            + "只输出 JSON：{\"conclusions\":[{\"conclusion\":\"\",\"supportMetric\":\"\","
            + "\"jumpRef\":\"/analysis\"}]}，不得输出 JSON 之外的内容。";

    private final RestTemplate restTemplate;
    private final ModelRuntimeRegistry runtimeRegistry;
    private final ObjectMapper objectMapper;

    @Autowired
    public ModelHttpClient(ModelRuntimeRegistry runtimeRegistry, ObjectMapper objectMapper) {
        this(defaultRestTemplate(), runtimeRegistry, objectMapper);
    }

    ModelHttpClient(RestTemplate restTemplate, ModelRuntimeRegistry runtimeRegistry,
                    ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.runtimeRegistry = runtimeRegistry;
        this.objectMapper = objectMapper;
    }

    static RestTemplate defaultRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
        factory.setReadTimeout(READ_TIMEOUT_MILLIS);
        return new RestTemplate(factory);
    }

    @Override
    public CallResult<SkillExtraction> extractSkillTags(long modelId, String jobName,
                                                        String jobDescription) {
        Invocation invocation = invoke(modelId, "SKILL_EXTRACT",
                SKILL_PROMPT + "\n岗位名称：" + safe(jobName) + "\n岗位描述：" + safe(jobDescription));
        SkillOutput output = parse(invocation.output(), SkillOutput.class, modelId, "SKILL_EXTRACT");
        return new CallResult<>(new SkillExtraction(toSkillTags(output.skills(), modelId),
                toSkillTags(output.tools(), modelId),
                toSkillTags(output.engineeringAbilities(), modelId),
                output.confidence()), invocation.tokenUsage());
    }

    @Override
    public CallResult<List<BatchSkillExtraction>> extractSkillTagsBatch(
            long modelId, List<JobInput> jobs) {
        if (jobs == null || jobs.isEmpty()) {
            return new CallResult<>(List.of(), 0);
        }
        StringBuilder prompt = new StringBuilder(SKILL_BATCH_PROMPT);
        for (JobInput job : jobs) {
            prompt.append("\n---\nid=").append(job.recordId())
                    .append("\n岗位名称：").append(safe(job.jobName()))
                    .append("\n岗位描述：").append(safe(job.jobDescription()));
        }
        Invocation invocation = invoke(modelId, "SKILL_EXTRACT_BATCH", prompt.toString());
        BatchSkillOutput output = parse(invocation.output(), BatchSkillOutput.class, modelId,
                "SKILL_EXTRACT_BATCH");
        if (output.results() == null) {
            throw invalidResponse(modelId, "SKILL_EXTRACT_BATCH", "缺少 results 字段");
        }
        Map<Long, BatchSkillItem> byId = new HashMap<>();
        for (BatchSkillItem item : output.results()) {
            if (item == null || item.id() == null) {
                throw invalidResponse(modelId, "SKILL_EXTRACT_BATCH", "results 缺少 id");
            }
            byId.put(item.id(), item);
        }
        List<BatchSkillExtraction> results = new ArrayList<>(jobs.size());
        for (JobInput job : jobs) {
            BatchSkillItem item = byId.get(job.recordId());
            if (item == null) {
                throw invalidResponse(modelId, "SKILL_EXTRACT_BATCH",
                        "缺少岗位 id 的抽取结果：" + job.recordId());
            }
            results.add(new BatchSkillExtraction(job.recordId(),
                    toSkillTags(item.skills(), modelId), toSkillTags(item.tools(), modelId),
                    toSkillTags(item.engineeringAbilities(), modelId), item.confidence()));
        }
        return new CallResult<>(results, invocation.tokenUsage());
    }

    private List<SkillTag> toSkillTags(List<SkillTagItem> items, long modelId) {
        if (items == null) {
            return List.of();
        }
        List<SkillTag> tags = new ArrayList<>(items.size());
        for (SkillTagItem item : items) {
            if (item == null || item.name() == null || item.name().isBlank()) {
                continue;
            }
            int aiSignal = item.aiSignal() == null ? 0 : item.aiSignal();
            if (aiSignal != 0 && aiSignal != 1) {
                throw invalidResponse(modelId, "SKILL_EXTRACT",
                        "aiSignal 仅允许 0/1：" + item.aiSignal());
            }
            tags.add(new SkillTag(item.name().trim(), trimToNull(item.evidence()), aiSignal));
        }
        return tags;
    }

    @Override
    public CallResult<AiCollabTagging> tagAiCollab(long modelId, String jobName,
                                                   String jobDescription) {
        Invocation invocation = invoke(modelId, "AI_COLLAB",
                AI_COLLAB_PROMPT + "\n岗位名称：" + safe(jobName) + "\n岗位描述："
                        + safe(jobDescription));
        AiCollabOutput output = parse(invocation.output(), AiCollabOutput.class, modelId,
                "AI_COLLAB");
        if (output.aiCollab() == null) {
            throw invalidResponse(modelId, "AI_COLLAB", "缺少 aiCollab 字段");
        }
        return new CallResult<>(new AiCollabTagging(output.aiCollab(), output.subtype()),
                invocation.tokenUsage());
    }

    @Override
    public CallResult<SoftCloudTagging> tagSoftDigitalCloud(long modelId, long companyId,
                                                            String companyName) {
        Invocation invocation = invoke(modelId, "SOFT_CLOUD",
                SOFT_CLOUD_PROMPT + "\n企业ID：" + companyId + "\n企业名称：" + safe(companyName));
        SoftCloudOutput output = parse(invocation.output(), SoftCloudOutput.class, modelId,
                "SOFT_CLOUD");
        if (output.aiFlag() == null) {
            throw invalidResponse(modelId, "SOFT_CLOUD", "缺少 aiFlag 字段");
        }
        return new CallResult<>(new SoftCloudTagging(output.aiFlag()), invocation.tokenUsage());
    }

    @Override
    public CallResult<String> classifyJobFamily(long modelId, String jobName,
                                                String jobDescription) {
        Invocation invocation = invoke(modelId, "JOB_FAMILY",
                JOB_FAMILY_PROMPT + "\n岗位名称：" + safe(jobName) + "\n岗位描述："
                        + safe(jobDescription));
        JobFamilyOutput output = parse(invocation.output(), JobFamilyOutput.class, modelId,
                "JOB_FAMILY");
        return new CallResult<>(output.jobFamily(), invocation.tokenUsage());
    }

    private Invocation invoke(long modelId, String taskType, String prompt) {
        AppliedModelConfig config = runtimeRegistry.find(modelId);
        if (config == null || config.baseUrl() == null || config.baseUrl().isBlank()) {
            throw new ModelCallException(ModelCallException.CODE_NOT_APPLIED,
                    "模型未生效或缺少调用地址：modelId=" + modelId + ", taskType=" + taskType);
        }
        return invokeWithConfig(config, taskType, prompt);
    }

    /**
     * 导入数据自动分析：将本批次统计交给外部大模型，解析摘要/新兴技能/置信度/技能热度变化。
     * 输出缺失关键字段或数值越界时显式失败，不返回伪造分析。
     */
    public CallResult<ImportAnalysisResultVO> analyzeImportData(long modelId, String dataSummary) {
        Invocation invocation = invoke(modelId, "IMPORT_ANALYSIS",
                IMPORT_ANALYSIS_PROMPT + "\n本批次统计：" + safe(dataSummary));
        return new CallResult<>(
                normalizeAnalysis(invocation.output(), modelId, "IMPORT_ANALYSIS"),
                invocation.tokenUsage());
    }

    /** 看板/分析页洞察：将当期岗位与技能统计交给外部大模型，输出摘要/新兴技能/置信度/热度变化。 */
    public CallResult<ImportAnalysisResultVO> analyzeOverviewData(long modelId, String dataSummary) {
        Invocation invocation = invoke(modelId, "OVERVIEW_ANALYSIS",
                OVERVIEW_ANALYSIS_PROMPT + "\n当期统计：" + safe(dataSummary));
        return new CallResult<>(
                normalizeAnalysis(invocation.output(), modelId, "OVERVIEW_ANALYSIS", false),
                invocation.tokenUsage());
    }

    /**
     * 年度关键结论：将年度统计摘要交给外部大模型，解析 3~5 条结论；空结论或字段缺失显式失败。
     */
    public CallResult<List<AnnualConclusion>> generateAnnualConclusions(long modelId,
                                                                        String dataSummary) {
        Invocation invocation = invoke(modelId, "ANNUAL_CONCLUSION",
                ANNUAL_CONCLUSION_PROMPT + "\n年度数据：" + safe(dataSummary));
        AnnualConclusionOutput output = parse(invocation.output(), AnnualConclusionOutput.class,
                modelId, "ANNUAL_CONCLUSION");
        if (output.conclusions() == null || output.conclusions().isEmpty()) {
            throw invalidResponse(modelId, "ANNUAL_CONCLUSION", "conclusions 为空");
        }
        List<AnnualConclusion> conclusions = new ArrayList<>();
        for (AnnualConclusionItem item : output.conclusions()) {
            String conclusion = item == null ? null : trimToNull(item.conclusion());
            String metric = item == null ? null : trimToNull(item.supportMetric());
            if (conclusion == null || metric == null) {
                throw invalidResponse(modelId, "ANNUAL_CONCLUSION",
                        "conclusion/supportMetric 为空");
            }
            String jumpRef = trimToNull(item.jumpRef());
            conclusions.add(new AnnualConclusion(conclusion, metric,
                    jumpRef == null ? "/analysis" : jumpRef));
            if (conclusions.size() >= 5) {
                break;
            }
        }
        return new CallResult<>(conclusions, invocation.tokenUsage());
    }

    /**
     * 人才需求预测：将历史月度有效职位序列、预测周期与筛选条件交给外部大模型，
     * 解析预测值/趋势方向/增长提示与置信度；输出缺失或越界显式失败。
     */
    public CallResult<DemandPrediction> predictDemand(long modelId, List<Double> series,
                                                      String horizon,
                                                      Map<String, String> filters) {
        Invocation invocation = invoke(modelId, "DEMAND_PREDICTION",
                DEMAND_PREDICTION_PROMPT + "\n历史月度序列：" + joinList(series)
                        + "\n预测周期：" + safe(horizon)
                        + "\n筛选条件：" + joinMap(filters));
        DemandPredictionOutput output = parse(invocation.output(), DemandPredictionOutput.class,
                modelId, "DEMAND_PREDICTION");
        if (output.predictedValue() == null || output.predictedValue() < 0) {
            throw invalidResponse(modelId, "DEMAND_PREDICTION",
                    "predictedValue 缺失或为负数：" + output.predictedValue());
        }
        String trend = normalizeTrend(output.trendDirection(), modelId);
        Double confidence = output.confidencePct();
        if (confidence == null || confidence < 0 || confidence > 100) {
            throw invalidResponse(modelId, "DEMAND_PREDICTION",
                    "confidencePct 缺失或越界：" + confidence);
        }
        return new CallResult<>(new DemandPrediction(round(output.predictedValue(), 2), trend,
                trimToNull(output.growthHint()), round(confidence, 1)), invocation.tokenUsage());
    }

    /**
     * 字段语义映射：标准字典精确匹配失败后，把表头与首行样例交给外部大模型映射到标准字段键。
     * targetField 必须属于标准字典或为 null；置信度越界显式失败。
     */
    public CallResult<List<FieldMappingSuggestion>> mapFields(long modelId, List<String> headers,
                                                              List<String> firstRow,
                                                              Map<String, String> standardFields) {
        Invocation invocation = invoke(modelId, "FIELD_MAPPING",
                FIELD_MAPPING_PROMPT + "\n标准字段字典：" + joinMap(standardFields)
                        + "\n文件表头：" + joinList(headers)
                        + "\n首行样例：" + joinList(firstRow));
        FieldMappingOutput output = parse(invocation.output(), FieldMappingOutput.class, modelId,
                "FIELD_MAPPING");
        if (output.mappings() == null) {
            throw invalidResponse(modelId, "FIELD_MAPPING", "mappings 缺失");
        }
        List<FieldMappingSuggestion> suggestions = new ArrayList<>(output.mappings().size());
        for (MappingItem item : output.mappings()) {
            if (item == null || item.header() == null || item.header().isBlank()) {
                throw invalidResponse(modelId, "FIELD_MAPPING", "mappings 缺少 header");
            }
            String target = trimToNull(item.targetField());
            if (target != null && !standardFields.containsKey(target)) {
                throw invalidResponse(modelId, "FIELD_MAPPING",
                        "targetField 不在标准字典：" + target);
            }
            Double confidence = item.confidencePct();
            if (confidence == null || confidence < 0 || confidence > 100) {
                throw invalidResponse(modelId, "FIELD_MAPPING",
                        "confidencePct 缺失或越界：" + confidence);
            }
            suggestions.add(new FieldMappingSuggestion(item.header().trim(), target,
                    round(confidence, 1), trimToNull(item.reason())));
        }
        return new CallResult<>(suggestions, invocation.tokenUsage());
    }

    /**
     * 技能标签自动映射：把导入阶段未映射的原始标签与标准标签候选交给外部大模型，
     * 由模型给出标准标签 id 与 0~1 置信度；无法判定时 standardTagId 为空。
     * 输出缺失/越界/编造候选 id 均显式失败，不返回伪造映射（INV-03 不改原文）。
     * Implements: spec.md#REQ-08、AC-10；plan.md#3.2 /internal/ai/map-skill-tags。
     */
    public CallResult<List<SkillTagMappingSuggestion>> mapSkillTags(
            long modelId, List<SkillTagMappingRequest.SkillTagItem> tags,
            List<SkillTagMappingRequest.StandardTagItem> candidates) {
        StringBuilder prompt = new StringBuilder(SKILL_TAG_MAPPING_PROMPT).append("\n待映射标签：");
        for (int index = 0; index < tags.size(); index++) {
            SkillTagMappingRequest.SkillTagItem tag = tags.get(index);
            prompt.append("\n").append(index + 1).append(") tagName=").append(safe(tag.tagName()))
                    .append(", tagType=").append(safe(tag.tagType()))
                    .append(", 原文=").append(safe(tag.rawText()));
        }
        prompt.append("\n标准标签候选：");
        Map<Long, SkillTagMappingRequest.StandardTagItem> byId = new HashMap<>();
        for (int index = 0; index < candidates.size(); index++) {
            SkillTagMappingRequest.StandardTagItem candidate = candidates.get(index);
            byId.put(candidate.id(), candidate);
            prompt.append("\n").append(index + 1).append(") id=").append(candidate.id())
                    .append(", tagName=").append(safe(candidate.tagName()))
                    .append(", tagCode=").append(safe(candidate.tagCode()))
                    .append(", tagType=").append(safe(candidate.tagType()));
        }
        Invocation invocation = invoke(modelId, "SKILL_TAG_MAPPING", prompt.toString());
        SkillTagMappingOutput output = parse(invocation.output(), SkillTagMappingOutput.class,
                modelId, "SKILL_TAG_MAPPING");
        if (output.mappings() == null) {
            throw invalidResponse(modelId, "SKILL_TAG_MAPPING", "mappings 缺失");
        }
        List<SkillTagMappingSuggestion> suggestions = new ArrayList<>(output.mappings().size());
        for (SkillMappingItem item : output.mappings()) {
            if (item == null || item.tagName() == null || item.tagName().isBlank()) {
                throw invalidResponse(modelId, "SKILL_TAG_MAPPING", "mappings 缺少 tagName");
            }
            Double confidence = item.confidence();
            if (confidence == null || confidence < 0 || confidence > 1) {
                throw invalidResponse(modelId, "SKILL_TAG_MAPPING",
                        "confidence 缺失或越界：" + confidence);
            }
            if (item.standardTagId() != null && !byId.containsKey(item.standardTagId())) {
                throw invalidResponse(modelId, "SKILL_TAG_MAPPING",
                        "standardTagId 不在候选中：" + item.standardTagId());
            }
            suggestions.add(new SkillTagMappingSuggestion(item.tagName().trim(),
                    item.standardTagId(), round(confidence, 2), trimToNull(item.reason())));
        }
        return new CallResult<>(suggestions, invocation.tokenUsage());
    }

    /** 导入自动分析：四阶段结论必须由模型产出，缺失即显式失败。 */
    private ImportAnalysisResultVO normalizeAnalysis(String output, long modelId,
                                                     String taskType) {
        return normalizeAnalysis(output, modelId, taskType, true);
    }

    /**
     * 校验并归一化大模型分析输出：置信度越界、技能名称缺失均显式失败。
     * 看板洞察提示词不要求导入四阶段结论，requireStageDetails=false 时对应字段留空，
     * 避免把未要求输出的字段误判为模型输出不完整（REQ-32/REQ-42）。
     */
    private ImportAnalysisResultVO normalizeAnalysis(String output, long modelId,
                                                     String taskType,
                                                     boolean requireStageDetails) {
        ImportAnalysisResultVO parsed = parse(output, ImportAnalysisResultVO.class, modelId,
                taskType);
        Double confidence = parsed.confidencePct();
        if (confidence == null || confidence < 0 || confidence > 100) {
            throw invalidResponse(modelId, taskType,
                    "confidencePct 缺失或越界：" + confidence);
        }
        List<String> emergingSkills = parsed.emergingSkills() == null ? List.of()
                : parsed.emergingSkills().stream()
                .filter(name -> name != null && !name.isBlank())
                .map(String::trim).toList();
        List<ImportAnalysisResultVO.MatchedSkillPoint> matchedSkillPoints = new ArrayList<>();
        if (parsed.matchedSkillPoints() != null) {
            for (ImportAnalysisResultVO.MatchedSkillPoint point : parsed.matchedSkillPoints()) {
                if (point == null || point.pointName() == null || point.pointName().isBlank()) {
                    throw invalidResponse(modelId, taskType, "matchedSkillPoints 缺少 pointName");
                }
                matchedSkillPoints.add(new ImportAnalysisResultVO.MatchedSkillPoint(
                        point.pointName().trim(), point.courseName(), point.evidence()));
            }
        }
        List<ImportAnalysisResultVO.SkillHeatChange> skillChanges = new ArrayList<>();
        if (parsed.skillChanges() != null) {
            for (ImportAnalysisResultVO.SkillHeatChange change : parsed.skillChanges()) {
                if (change == null || change.skillName() == null
                        || change.skillName().isBlank()) {
                    throw invalidResponse(modelId, taskType, "skillChanges 缺少 skillName");
                }
                skillChanges.add(change);
            }
        }
        return new ImportAnalysisResultVO(
                parsed.summary() == null ? "" : parsed.summary().trim(), emergingSkills,
                matchedSkillPoints, confidence, parsed.confidenceBenchmarkGapPp(), skillChanges,
                stageDetail(parsed.jobStandardizationDetail(), "jobStandardizationDetail",
                        modelId, taskType, requireStageDetails),
                stageDetail(parsed.skillExtractionDetail(), "skillExtractionDetail",
                        modelId, taskType, requireStageDetails),
                stageDetail(parsed.heatAnalysisDetail(), "heatAnalysisDetail",
                        modelId, taskType, requireStageDetails),
                stageDetail(parsed.trendPredictionDetail(), "trendPredictionDetail",
                        modelId, taskType, requireStageDetails),
                modelVersion(modelId));
    }

    /** 实际调用模型的版本标识：取运行时配置的模型名；缺失时不伪造。 */
    private String modelVersion(long modelId) {
        AppliedModelConfig config = runtimeRegistry.find(modelId);
        return config == null ? null : trimToNull(config.modelName());
    }

    /** 导入分析要求四阶段结论必须由模型基于样本产出，缺失时显式失败，不伪造。 */
    private String requireDetail(String detail, String field, long modelId, String taskType) {
        if (detail == null || detail.isBlank()) {
            throw invalidResponse(modelId, taskType, field + " 缺失");
        }
        return detail.trim();
    }

    /** 四阶段结论：必填场景严格校验；非必填场景（看板洞察）缺失时保留 null。 */
    private String stageDetail(String detail, String field, long modelId, String taskType,
                               boolean required) {
        if (required) {
            return requireDetail(detail, field, modelId, taskType);
        }
        return detail == null || detail.isBlank() ? null : detail.trim();
    }

    /** 连通性测试：按指定配置发起一次最小调用，返回模型原始回复；失败由调用方显式展示。 */
    public String testConnection(AppliedModelConfig config) {
        return invokeWithConfig(config, "CONNECTION_TEST", "请只回复：OK").output();
    }

    private Invocation invokeWithConfig(AppliedModelConfig config, String taskType, String prompt) {
        long modelId = config.modelId() == null ? 0L : config.modelId();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (config.apiKey() != null && !config.apiKey().isBlank()) {
            headers.setBearerAuth(config.apiKey());
        }
        if ("API".equalsIgnoreCase(config.accessType())) {
            return invokeChatCompletions(config, prompt, modelId, taskType, headers);
        }
        HttpEntity<Map<String, String>> request =
                new HttpEntity<>(Map.of("prompt", prompt), headers);

        long startedAt = System.currentTimeMillis();
        ModelResponse response;
        try {
            response = restTemplate.postForObject(config.baseUrl(), request, ModelResponse.class);
        } catch (ResourceAccessException ex) {
            long duration = System.currentTimeMillis() - startedAt;
            String code = isTimeout(ex)
                    ? ModelCallException.CODE_TIMEOUT : ModelCallException.CODE_UNAVAILABLE;
            throw new ModelCallException(code, "模型调用失败 modelId=" + modelId
                    + ", taskType=" + taskType + ", durationMs=" + duration
                    + ", cause=" + ex.getMessage(), ex);
        } catch (RestClientException ex) {
            long duration = System.currentTimeMillis() - startedAt;
            throw new ModelCallException(ModelCallException.CODE_UNAVAILABLE,
                    "模型服务不可用 modelId=" + modelId + ", taskType=" + taskType
                            + ", durationMs=" + duration + ", cause=" + ex.getMessage(), ex);
        }

        long duration = System.currentTimeMillis() - startedAt;
        if (response == null || response.output() == null || response.output().isBlank()) {
            throw new ModelCallException(ModelCallException.CODE_INVALID_RESPONSE,
                    "模型返回空结果 modelId=" + modelId + ", taskType=" + taskType
                            + ", durationMs=" + duration);
        }
        return new Invocation(response.output(),
                response.tokenUsage() == null ? 0L : response.tokenUsage());
    }

    /**
     * OpenAI 兼容调用（DeepSeek/OpenAI 等）：POST {baseUrl}/chat/completions，
     * 提示词作为 user 消息，解析 choices[0].message.content（去除 Markdown 代码围栏）与 usage.total_tokens。
     */
    private Invocation invokeChatCompletions(AppliedModelConfig config, String prompt, long modelId,
                                             String taskType, HttpHeaders headers) {
        String url = chatCompletionsUrl(config.baseUrl());
        String modelName = resolveModelName(config);
        Map<String, Object> body = Map.of(
                "model", modelName,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "temperature", 0);

        long startedAt = System.currentTimeMillis();
        String raw;
        try {
            raw = restTemplate.postForObject(url, new HttpEntity<>(body, headers), String.class);
        } catch (ResourceAccessException ex) {
            long duration = System.currentTimeMillis() - startedAt;
            String code = isTimeout(ex)
                    ? ModelCallException.CODE_TIMEOUT : ModelCallException.CODE_UNAVAILABLE;
            throw new ModelCallException(code, "模型调用失败 modelId=" + modelId
                    + ", taskType=" + taskType + ", durationMs=" + duration
                    + ", cause=" + ex.getMessage(), ex);
        } catch (RestClientException ex) {
            long duration = System.currentTimeMillis() - startedAt;
            throw new ModelCallException(ModelCallException.CODE_UNAVAILABLE,
                    "模型服务不可用 modelId=" + modelId + ", taskType=" + taskType
                            + ", durationMs=" + duration + ", cause=" + ex.getMessage(), ex);
        }

        long duration = System.currentTimeMillis() - startedAt;
        ChatResponse response;
        try {
            response = raw == null ? null : objectMapper.readValue(raw, ChatResponse.class);
        } catch (JsonProcessingException ex) {
            throw new ModelCallException(ModelCallException.CODE_INVALID_RESPONSE,
                    "模型响应不是合法 JSON：modelId=" + modelId + ", taskType=" + taskType,
                    ex);
        }
        String content = response == null || response.choices() == null
                || response.choices().isEmpty() || response.choices().get(0) == null
                || response.choices().get(0).message() == null
                ? null : response.choices().get(0).message().content();
        String output = stripCodeFence(content);
        if (output.isBlank()) {
            throw new ModelCallException(ModelCallException.CODE_INVALID_RESPONSE,
                    "模型返回空结果 modelId=" + modelId + ", taskType=" + taskType
                            + ", durationMs=" + duration);
        }
        long tokens = response.usage() == null || response.usage().total_tokens() == null
                ? 0L : response.usage().total_tokens();
        return new Invocation(output, tokens);
    }

    /** 模型标识：DeepSeek 兼容官方模型名（配置名写成 deepseek 时回退 deepseek-chat）。 */
    private static String resolveModelName(AppliedModelConfig config) {
        String name = config.modelName() == null ? "" : config.modelName().trim();
        if (name.isEmpty()) {
            return "default";
        }
        String baseUrl = config.baseUrl() == null ? "" : config.baseUrl().toLowerCase();
        if ("deepseek".equalsIgnoreCase(name) && baseUrl.contains("deepseek")) {
            return "deepseek-chat";
        }
        return name;
    }

    private static String chatCompletionsUrl(String baseUrl) {
        String base = baseUrl.trim();
        if (base.endsWith("/chat/completions")) {
            return base;
        }
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/chat/completions";
    }

    /** 兼容真实模型常见的 ```json ... ``` 代码围栏输出。 */
    private static String stripCodeFence(String content) {
        if (content == null) {
            return "";
        }
        String trimmed = content.trim();
        if (!trimmed.startsWith("```")) {
            return trimmed;
        }
        int firstLineEnd = trimmed.indexOf('\n');
        if (firstLineEnd > 0) {
            trimmed = trimmed.substring(firstLineEnd + 1);
        }
        if (trimmed.endsWith("```")) {
            trimmed = trimmed.substring(0, trimmed.length() - 3);
        }
        return trimmed.trim();
    }

    private <T> T parse(String output, Class<T> type, long modelId, String taskType) {
        try {
            T value = objectMapper.readValue(output, type);
            if (value == null) {
                throw invalidResponse(modelId, taskType, "输出为空值");
            }
            return value;
        } catch (JsonProcessingException ex) {
            throw new ModelCallException(ModelCallException.CODE_INVALID_RESPONSE,
                    "模型输出不是合法 JSON：modelId=" + modelId + ", taskType=" + taskType,
                    ex);
        }
    }

    private static ModelCallException invalidResponse(long modelId, String taskType, String reason) {
        return new ModelCallException(ModelCallException.CODE_INVALID_RESPONSE,
                "模型输出不完整：modelId=" + modelId + ", taskType=" + taskType
                        + ", reason=" + reason);
    }

    private static boolean isTimeout(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String joinList(List<?> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return values.stream().map(String::valueOf).reduce((left, right) -> left + ", " + right)
                .orElse("");
    }

    private static String joinMap(Map<String, String> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return values.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .reduce((left, right) -> left + "; " + right).orElse("");
    }

    private static String normalizeTrend(String trend, long modelId) {
        String value = trend == null ? "" : trend.trim();
        return switch (value) {
            case "升", "上升", "UP" -> "升";
            case "降", "下降", "DOWN" -> "降";
            case "平", "平稳", "FLAT" -> "平";
            default -> throw invalidResponse(modelId, "DEMAND_PREDICTION",
                    "trendDirection 非法：" + trend);
        };
    }

    private static double round(double value, int scale) {
        double factor = Math.pow(10, scale);
        return Math.round(value * factor) / factor;
    }

    /** 外部大模型预测结果（统计回测 MAPE 由调用方计算）。 */
    public record DemandPrediction(double predictedValue, String trendDirection,
                                   String growthHint, double confidencePct) {
    }

    /** 字段语义映射建议：targetField 为 null 表示无法匹配。 */
    public record FieldMappingSuggestion(String header, String targetField, double confidencePct,
                                         String reason) {
    }

    /** 技能标签映射建议：standardTagId 为 null 表示模型无法判定或置信度不足。 */
    public record SkillTagMappingSuggestion(String tagName, Long standardTagId, Double confidence,
                                            String reason) {
    }

    /** 年度关键结论：conclusion/supportMetric 非空，jumpRef 由调用方做白名单校验。 */
    public record AnnualConclusion(String conclusion, String supportMetric, String jumpRef) {
    }

    private record AnnualConclusionOutput(List<AnnualConclusionItem> conclusions) {
    }

    private record AnnualConclusionItem(String conclusion, String supportMetric, String jumpRef) {
    }

    private record ModelResponse(String output, Long tokenUsage) {
    }

    private record DemandPredictionOutput(Double predictedValue, String trendDirection,
                                          String growthHint, Double confidencePct) {
    }

    private record FieldMappingOutput(List<MappingItem> mappings) {
    }

    private record MappingItem(String header, String targetField, Double confidencePct,
                               String reason) {
    }

    private record SkillTagMappingOutput(List<SkillMappingItem> mappings) {
    }

    private record SkillMappingItem(String tagName, Long standardTagId, Double confidence,
                                    String reason) {
    }

    private record ChatResponse(List<ChatChoice> choices, ChatUsage usage) {
    }

    private record ChatChoice(ChatMessage message) {
    }

    private record ChatMessage(String content) {
    }

    private record ChatUsage(Integer total_tokens) {
    }

    private record Invocation(String output, long tokenUsage) {
    }

    private record SkillOutput(List<SkillTagItem> skills, List<SkillTagItem> tools,
                               List<SkillTagItem> engineeringAbilities, String confidence) {
    }

    private record BatchSkillOutput(List<BatchSkillItem> results) {
    }

    private record BatchSkillItem(Long id, List<SkillTagItem> skills, List<SkillTagItem> tools,
                                  List<SkillTagItem> engineeringAbilities, String confidence) {
    }

    private record SkillTagItem(String name, String evidence, Integer aiSignal) {
    }

    private record AiCollabOutput(Boolean aiCollab, String subtype) {
    }

    private record SoftCloudOutput(Integer aiFlag) {
    }

    private record JobFamilyOutput(String jobFamily) {
    }
}
