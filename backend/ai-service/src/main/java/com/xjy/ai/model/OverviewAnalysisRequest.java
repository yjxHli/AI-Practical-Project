package com.xjy.ai.model;

import java.util.List;

/**
 * 看板/分析页 AI 洞察请求：按当前筛选周期汇总的岗位与技能统计，供外部大模型生成分析洞察。
 * Implements: spec.md#REQ-32、REQ-42；plan.md#3.2 /internal/ai/analyze-overview。
 */
public record OverviewAnalysisRequest(
        String periodLabel,
        long totalJobs,
        long skillTagTotal,
        long newSkillCount,
        List<SkillFrequency> topSkills) {

    /** 热门技能：频次、热度指数与同比增速（无历史数据时 growthPct 为 null）。 */
    public record SkillFrequency(String skillName, long recordCount, Double heatIndex,
                                 Double growthPct) {
    }
}
