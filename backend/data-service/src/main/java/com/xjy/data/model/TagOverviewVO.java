package com.xjy.data.model;

import java.util.List;

/**
 * 标签体系概览：全部标准标签项数与各独立分类项数/占比（占比=分类项数÷全部项数×100）。
 * Implements: spec.md#REQ-07；plan.md#3.2 /api/v1/skill-tags/overview。
 */
public record TagOverviewVO(long totalTags, List<CategoryCount> categories) {

    public record CategoryCount(String category, long tagCount, double ratio) {
    }
}
