package com.xjy.data.model;

import java.util.List;

/**
 * 看板/分析页 AI 洞察响应：摘要、新兴技能预警、置信度与技能热度变化。
 * 数量类指标以库内统计为准；模型不可用时 status=UNAVAILABLE 且保留本地统计口径。
 * Implements: spec.md#REQ-32、REQ-42；plan.md#3.2 /api/v1/analysis/ai-insight。
 */
public record AiInsightVO(
        String periodLabel,
        String status,
        String message,
        String summary,
        long totalJobs,
        long skillTagTotal,
        long newSkillCount,
        List<EmergingSkill> emergingSkills,
        Double confidencePct,
        Double confidenceBenchmarkGapPp,
        List<SkillChange> skillChanges) {

    /** 新兴技能：增长率为同比/模型估计值，预警级别按增长率分档。 */
    public record EmergingSkill(String skillName, Double growthPct, String warningLevel,
                                Double heatIndex) {
    }

    /** 技能热度变化：growthPct 为相对上期增长率，heatIndex 为库内热度指数。 */
    public record SkillChange(String skillName, Double growthPct, Double heatIndex) {
    }
}
