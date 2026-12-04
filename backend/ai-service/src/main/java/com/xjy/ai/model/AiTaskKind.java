package com.xjy.ai.model;

/**
 * AI 任务类型：核心任务=导入校验等人工交互链路；非核心任务=后台批量 AI 任务。
 * Implements: spec.md#ASM-12、INV-10；REQ-69、AC-71。
 */
public enum AiTaskKind {

    CORE("核心任务（人工交互链路）"),
    SKILL_TAGGING("技能打标"),
    SYNONYM_ANALYSIS("同义词分析"),
    SUGGESTION_REPORT("建议报告生成");

    private final String label;

    AiTaskKind(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 非核心任务在配额用尽时暂停调用（INV-10）。 */
    public boolean isNonCore() {
        return this != CORE;
    }
}
