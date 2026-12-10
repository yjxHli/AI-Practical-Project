package com.xjy.ai.model;

import java.util.List;

/**
 * 导入自动分析结果：外部大模型基于本批次表格样本与课程技能点快照，输出匹配到的课程技能点、
 * 未覆盖的新兴技能预警、摘要/置信度/热度变化，以及岗位标准化、技能抽取、热度计算、趋势预测四阶段结论。
 * 数量类指标由 data-service 以库内统计为准回填，不采信模型估计值。
 * Implements: spec.md#REQ-06、REQ-56、REQ-18；plan.md#3.2 /internal/ai/analyze-import。
 */
public record ImportAnalysisResultVO(
        String summary,
        List<String> emergingSkills,
        List<MatchedSkillPoint> matchedSkillPoints,
        Double confidencePct,
        Double confidenceBenchmarkGapPp,
        List<SkillHeatChange> skillChanges,
        String jobStandardizationDetail,
        String skillExtractionDetail,
        String heatAnalysisDetail,
        String trendPredictionDetail,
        String modelVersion) {

    /** 岗位命中的课程已有技能点（pointName 必须来自课程技能点快照）。 */
    public record MatchedSkillPoint(String pointName, String courseName, String evidence) {
    }

    /** 技能热度相对上期的增长率（百分比数值）。 */
    public record SkillHeatChange(String skillName, Double growthPct) {
    }
}
