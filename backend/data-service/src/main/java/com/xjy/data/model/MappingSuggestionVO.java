package com.xjy.data.model;

/**
 * ai-service 预映射标准输出（字段名沿用标准提示词固定拼写 databseFieldKey/databseFieldValue）。
 * Implements: plan.md#3.2 ai-service 内部接口、#5.2 ⑤；spec.md#REQ-04。
 */
public record MappingSuggestionVO(String mappingField, String databseFieldKey, String databseFieldValue,
                                  String matchType, String level, String status) {
}
