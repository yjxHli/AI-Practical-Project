package com.xjy.data.model;

import java.util.List;

/**
 * 标签合并命令：从多选语义相同标签中指定保留标签，其余标签映射统一指向保留标签。
 * Implements: spec.md#REQ-07、AC-67；plan.md#3.2 POST /api/v1/skill-tags/merge。
 */
public record TagMergeCommand(Long keepTagId, List<Long> mergedTagIds) {
}
