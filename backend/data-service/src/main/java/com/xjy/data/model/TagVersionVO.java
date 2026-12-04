package com.xjy.data.model;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 标签变更版本记录（tag_change_log）：变更类型/合并指向/变更内容/操作人/时间。
 * Implements: spec.md#REQ-07；plan.md#3.2 /api/v1/skill-tags/{id}/versions。
 */
public record TagVersionVO(long id, String changeType, Long mergedFromTagId, Long mergedToTagId,
                           JsonNode payload, String operator, String createdAt) {
}
