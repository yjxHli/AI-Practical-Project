package com.xjy.data.model;

import java.util.List;

/**
 * AI 协同岗位结构卡响应：总占比（中心）、固定 2 子类图例占比、同比提升 PP。
 * 两子类占比之和=总占比；占比保留 1 位小数；分母缺失时占比为 null（不显示 0%）。
 * Implements: spec.md#REQ-30、AC-72、INV-04；plan.md#3.2 AiCollabVO。
 */
public record AiCollabVO(
    Double totalRatioPercent,
    List<SubtypeRatio> subtypes,
    PpChange yoyPp,
    String dataScopeLabel,
    boolean labelingInProgress) {

    /** 子类图例：aiCollabType 取值 AI_APP_DEV/AI_TEST_OPS（AI 打标输出，INV-04 不可修正）。 */
    public record SubtypeRatio(String aiCollabType, String label, Double ratioPercent) {
    }

    /** 同比提升=本期占比−上年同期占比（百分点差值）；任一期分母缺失时不可计算。 */
    public record PpChange(boolean computable, Double pp) {
    }
}
