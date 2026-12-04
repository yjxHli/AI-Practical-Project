package com.xjy.data.model;

/**
 * 外部专家录入评审意见请求。
 * Implements: spec.md#REQ-61、AC-63；plan.md#3.2 `/api/v1/reports/{id}/review-opinions`。
 */
public record ReviewOpinionCmd(String expertName, String opinionText) {
}
