package com.xjy.data.service;

import com.xjy.data.model.MappingRuleVO;
import com.xjy.data.model.MappingSuggestionVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * ai-service 标准预映射输出适配：level%（如 89%）→ confidence 数值，status=待映射 → needConfirm，
 * matchType → suggestion；固定拼写 databseFieldKey/databseFieldValue 原样接收。
 * Implements: spec.md#REQ-04、AC-78；plan.md#3.2 MappingSuggestionVO。
 */
@Service
public class MappingSuggestionAdapter {

    private static final String SOURCE_AI = "AI";
    private static final String STATUS_PENDING_MAPPING = "待映射";

    public List<MappingRuleVO> toRules(List<MappingSuggestionVO> suggestions) {
        if (suggestions == null) {
            return List.of();
        }
        return suggestions.stream().map(this::toRule).toList();
    }

    public MappingRuleVO toRule(MappingSuggestionVO suggestion) {
        if (suggestion == null || suggestion.mappingField() == null
                || suggestion.mappingField().isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "AI 预映射结果缺少映射字段名（mappingField）");
        }
        return new MappingRuleVO(suggestion.mappingField(), suggestion.databseFieldKey(),
                parseConfidence(suggestion.level()), SOURCE_AI, suggestion.matchType(),
                STATUS_PENDING_MAPPING.equals(suggestion.status()));
    }

    /** "89%" → 89；缺失或非数值时返回 null（展示为未知置信度，不臆造数值）。 */
    private static Integer parseConfidence(String level) {
        if (level == null || level.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(level.replace("%", "").trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
