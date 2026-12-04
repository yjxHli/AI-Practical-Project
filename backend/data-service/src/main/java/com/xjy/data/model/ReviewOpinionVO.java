package com.xjy.data.model;

/**
 * 外部专家评审意见（review_opinions_json 单条）。
 * Implements: spec.md#REQ-61、AC-63；plan.md#3.2 `/api/v1/reports/{id}/review-opinions`。
 */
public record ReviewOpinionVO(String expertName, String opinionText, String recordedAt) {
}
