package com.xjy.curriculum.model;

/**
 * 建议生成结果（data-service 内部接口返回的建议条目子集）。
 * Implements: spec.md#REQ-54、AC-54；plan.md#3.2 SuggestionItemVO（v3.42.0）。
 */
public record SuggestionCreatedVO(long id, String adjNo, String type, String priority,
                                  String description, String status) {
}
