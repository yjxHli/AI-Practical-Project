package com.xjy.data.model;

/**
 * 紧缺双向指标响应："课程有、岗位无"与"岗位要、课程无"两个数量分别展示。
 * 口径见 spec.md 术语表；数值无法计算时返回 503 显式失败，不返回空集合（UH-17）。
 * Implements: spec.md#REQ-15、AC-19；plan.md#3.2 `/api/v1/dashboard/shortage`。
 */
public record ShortageVO(
    long courseOnlyCount,
    long jobOnlyCount) {
}
