package com.xjy.data.model;

/**
 * 登录页品牌统计（去重口径实时计算）。
 * jobDemand 岗位需求数、skillTags 技能标签数、enterprises 覆盖企业数（按公司名称去重）、
 * cities 覆盖城市数、records 招聘记录数（与岗位需求 1:1，OPEN-04）。
 * Implements: plan.md#3.2 /api/v1/brand/stats；spec.md#REQ-28、AC-33。
 */
public record BrandStatsVO(long jobDemand, long skillTags, long enterprises, long cities, long records) {
}
