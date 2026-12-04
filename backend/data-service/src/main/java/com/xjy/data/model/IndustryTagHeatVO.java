package com.xjy.data.model;

/**
 * 产业技能标签热度（滚动 12 个月同比），供 curriculum-service 生成课程更新提示。
 * growthRate 为上期频次为 0 时的显式 null（不可计算）。
 * Implements: spec.md#REQ-54、AC-54；plan.md#3.2 `/internal/data/industry-tag-heat`。
 */
public record IndustryTagHeatVO(String sourceTagRef, String tagName, String tagType,
                                long currentFreq, long previousFreq, Double growthRate) {
}
