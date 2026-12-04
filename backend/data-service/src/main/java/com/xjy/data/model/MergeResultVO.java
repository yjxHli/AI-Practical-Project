package com.xjy.data.model;

import java.util.List;

/**
 * 标签合并结果：保留标签、被合并标签与受影响的映射数（合并后统计口径随之反映）。
 * Implements: spec.md#REQ-07、AC-67；plan.md#3.2 /api/v1/skill-tags/merge。
 */
public record MergeResultVO(long keepTagId, List<Long> mergedTagIds, int affectedMappingCount) {
}
