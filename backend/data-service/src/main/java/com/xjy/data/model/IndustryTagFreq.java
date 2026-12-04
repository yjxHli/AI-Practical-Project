package com.xjy.data.model;

/**
 * 产业技能标签本期/上期频次聚合行（增长率由服务层计算）。
 * Implements: spec.md#REQ-54、AC-54；plan.md#3.2 `/internal/data/industry-tag-heat`。
 */
public record IndustryTagFreq(String sourceTagRef, String tagName, String tagType,
                              long currentFreq, long previousFreq) {
}
