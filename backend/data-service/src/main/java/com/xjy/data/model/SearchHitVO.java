package com.xjy.data.model;

/**
 * 全局检索命中项（岗位/技能/企业）。
 * Implements: plan.md#3.77.0 /api/v1/global/search；spec.md#REQ-40。
 */
public record SearchHitVO(String type, String title, String subtitle) {
}
