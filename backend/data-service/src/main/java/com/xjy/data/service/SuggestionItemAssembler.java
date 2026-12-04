package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionItemVO;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 建议条目展示装配：类型/状态转中文、dataTags JSON 解析、可选字段透传。
 * 采纳与清单共用，避免展示口径分叉。
 * Implements: spec.md#REQ-20、REQ-21、REQ-47；plan.md#3.2 SuggestionItemVO。
 */
@Component
public class SuggestionItemAssembler {

    private static final Map<String, String> TYPE_LABELS = Map.of(
            "DIRECTION", "专业方向",
            "COURSE_CONTENT", "课程内容",
            "SKILL_POINT", "知识技能点");
    private static final Map<String, String> STATUS_LABELS = Map.of(
            "PENDING", "待确认",
            "CONFIRMED", "已确认",
            "ARCHIVED", "归档参考");

    private final ObjectMapper objectMapper;

    public SuggestionItemAssembler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public SuggestionItemVO toItem(SuggestionEntity entity, String status, int version) {
        return new SuggestionItemVO(entity.getId(), entity.getSuggestionCode(),
                TYPE_LABELS.getOrDefault(entity.getSuggestionType(), entity.getSuggestionType()),
                entity.getPriority(), entity.getDescription(), parseDataTags(entity.getDataTagsJson()),
                entity.getEvidenceSource(), entity.getConfidencePct(), statusLabel(status),
                entity.getResponsibleOrg(), entity.getTargetGrade(), entity.getImpactScope(),
                version);
    }

    public List<String> parseDataTags(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("建议数据标签解析失败", ex);
        }
    }

    public String toDataTagsJson(List<String> tags) {
        try {
            return objectMapper.writeValueAsString(tags);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("建议数据标签序列化失败", ex);
        }
    }

    private static String statusLabel(String status) {
        return STATUS_LABELS.getOrDefault(status, status);
    }
}
