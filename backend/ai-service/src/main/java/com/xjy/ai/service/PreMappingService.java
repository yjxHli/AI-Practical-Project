package com.xjy.ai.service;

import com.xjy.ai.client.ModelHttpClient;
import com.xjy.ai.model.AiTaskKind;
import com.xjy.ai.model.MappingSuggestionVO;
import com.xjy.ai.mq.TaggingModelClient;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 字段预映射：标准字典精确匹配作为确定性基线，未命中表头调用外部大模型做语义映射并返回置信度；
 * 模型不可用时显式 503，由 data-service 转人工全量映射兜底（UH-04）。
 * 输出契约固定拼写 databseFieldKey/databseFieldValue。
 * Implements: spec.md#REQ-04、AC-77；plan.md#3.2 /internal/ai/pre-mapping（2026-12-02 用户裁决：
 * 未命中字段由外部大模型语义映射）。
 */
@Service
public class PreMappingService {

    private static final Map<String, String> STANDARD_FIELDS = standardFields();
    private static final int CONFIRM_CONFIDENCE_THRESHOLD = 80;

    private final ModelRouteService modelRouteService;
    private final ModelHttpClient modelHttpClient;
    private final QuotaGuard quotaGuard;

    public PreMappingService(ModelRouteService modelRouteService, ModelHttpClient modelHttpClient,
                             QuotaGuard quotaGuard) {
        this.modelRouteService = modelRouteService;
        this.modelHttpClient = modelHttpClient;
        this.quotaGuard = quotaGuard;
    }

    public List<MappingSuggestionVO> preMapping(List<String> headers, List<String> firstRow) {
        if (headers == null || headers.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "预映射表头不能为空");
        }
        MappingSuggestionVO[] results = new MappingSuggestionVO[headers.size()];
        List<Integer> unmatchedIndexes = new ArrayList<>();
        List<String> unmatchedHeaders = new ArrayList<>();
        for (int index = 0; index < headers.size(); index++) {
            String header = headers.get(index) == null ? "" : headers.get(index).trim();
            String value = valueAt(firstRow, index);
            String field = resolveStandardField(header);
            if (field != null) {
                results[index] = new MappingSuggestionVO(header, field, value,
                        "精确匹配", "100%", "已映射");
            } else {
                unmatchedIndexes.add(index);
                unmatchedHeaders.add(header);
            }
        }
        if (unmatchedHeaders.isEmpty()) {
            return List.of(results);
        }

        Long selected = modelRouteService.selectModel();
        if (selected == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "未配置可用的 AI 模型，无法执行字段语义映射");
        }
        long modelId = selected;
        quotaGuard.checkAllowed(AiTaskKind.CORE, modelId);
        long startedAt = System.currentTimeMillis();
        try {
            TaggingModelClient.CallResult<List<ModelHttpClient.FieldMappingSuggestion>> result =
                    modelHttpClient.mapFields(modelId, unmatchedHeaders, firstRow, STANDARD_FIELDS);
            modelRouteService.recordResult(modelId, true, System.currentTimeMillis() - startedAt);
            if (result.tokenUsage() > 0) {
                quotaGuard.recordUsage(modelId, result.tokenUsage());
            }
            Map<String, ModelHttpClient.FieldMappingSuggestion> byHeader = new LinkedHashMap<>();
            for (ModelHttpClient.FieldMappingSuggestion suggestion : result.value()) {
                byHeader.putIfAbsent(suggestion.header(), suggestion);
            }
            for (int position = 0; position < unmatchedHeaders.size(); position++) {
                int index = unmatchedIndexes.get(position);
                String header = unmatchedHeaders.get(position);
                ModelHttpClient.FieldMappingSuggestion suggestion = byHeader.get(header);
                if (suggestion == null || suggestion.targetField() == null) {
                    results[index] = new MappingSuggestionVO(header, null, valueAt(firstRow, index),
                            "无匹配", "0%", "待映射");
                    continue;
                }
                boolean needConfirm = suggestion.confidencePct() < CONFIRM_CONFIDENCE_THRESHOLD;
                results[index] = new MappingSuggestionVO(header, suggestion.targetField(),
                        valueAt(firstRow, index), "语义匹配",
                        Math.round(suggestion.confidencePct()) + "%",
                        needConfirm ? "待映射" : "已映射");
            }
            return List.of(results);
        } catch (RuntimeException ex) {
            modelRouteService.recordResult(modelId, false, System.currentTimeMillis() - startedAt);
            if (ex instanceof ApiException apiException) {
                throw apiException;
            }
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "字段语义映射失败：" + (ex.getMessage() == null ? "未知错误" : ex.getMessage()));
        }
    }

    private static String valueAt(List<String> firstRow, int index) {
        return firstRow != null && index < firstRow.size() ? firstRow.get(index) : null;
    }

    private static String resolveStandardField(String header) {
        if (header.isEmpty()) {
            return null;
        }
        for (Map.Entry<String, String> field : STANDARD_FIELDS.entrySet()) {
            if (field.getValue().equals(header) || field.getKey().equalsIgnoreCase(header)) {
                return field.getKey();
            }
        }
        return null;
    }

    /** 标准字段字典（键→中文名）：与 data-service 导入解析字典保持一致，共 32 项。 */
    private static Map<String, String> standardFields() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("companyName", "公司名称");
        fields.put("jobName", "岗位名称");
        fields.put("industry", "行业");
        fields.put("salary", "薪资");
        fields.put("workLocation", "工作地点");
        fields.put("workExperience", "工作年限");
        fields.put("ageRequirement", "年龄要求");
        fields.put("languageRequirement", "语言要求");
        fields.put("jobType", "职位类型");
        fields.put("educationRequirement", "学历要求");
        fields.put("majorRequirement", "专业要求");
        fields.put("genderRequirement", "性别要求");
        fields.put("publishDate", "发布日期");
        fields.put("jd", "岗位描述");
        fields.put("recruitmentReq", "招聘需求");
        fields.put("province", "所在省份");
        fields.put("district", "所在区域");
        fields.put("workAddress", "工作地址");
        fields.put("benefits", "福利");
        fields.put("contactName", "联系人");
        fields.put("contactPhone", "联系电话");
        fields.put("jobStatus", "职位状态");
        fields.put("jobTags", "职位标签");
        fields.put("department", "所属部门");
        fields.put("subordinateCount", "下属人数");
        fields.put("relatedCompanyName", "关联公司名称");
        fields.put("hrAgencyInfo", "人力资源机构信息");
        fields.put("hrAgencyCert", "人力资源机构认证信息");
        fields.put("agencyRelationCert", "代招关系认证");
        fields.put("companyIntro", "公司简介");
        fields.put("companyScale", "公司规模");
        fields.put("companyAddress", "公司地址");
        return Collections.unmodifiableMap(fields);
    }
}
