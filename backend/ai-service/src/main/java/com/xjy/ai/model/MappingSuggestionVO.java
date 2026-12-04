package com.xjy.ai.model;

/**
 * 字段预映射标准输出（标准提示词字段，固定拼写 databseFieldKey/databseFieldValue）。
 * Implements: plan.md#3.2 /internal/ai/pre-mapping；spec.md#REQ-04、AC-77。
 */
public record MappingSuggestionVO(String mappingField, String databseFieldKey, String databseFieldValue,
                                  String matchType, String level, String status) {
}
