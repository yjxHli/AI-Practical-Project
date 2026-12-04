package com.xjy.curriculum.model;

/**
 * 产业技能标签热度（data-service `/internal/data/industry-tag-heat` 契约）。
 * growthRate 为上期频次为 0 时的显式 null。
 * Implements: spec.md#REQ-54、AC-54；plan.md#3.2 `/internal/data/industry-tag-heat`。
 */
public record IndustryTagHeat(String sourceTagRef, String tagName, String tagType,
                              long currentFreq, long previousFreq, Double growthRate) {
}
