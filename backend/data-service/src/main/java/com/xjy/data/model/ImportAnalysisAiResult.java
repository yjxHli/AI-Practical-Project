package com.xjy.data.model;

import java.util.List;

/**
 * 导入自动分析 AI 结果：大模型基于本批次表格样本判断课程已有技能点覆盖情况，
 * 输出匹配到的技能点、未覆盖的新兴技能预警，以及四阶段结论与摘要/置信度/热度变化。
 * 数量类指标仍以库内统计为准，不采信模型估计值。
 * Implements: spec.md#REQ-06、REQ-56；plan.md#3.2 /internal/ai/analyze-import。
 */
public record ImportAnalysisAiResult(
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

    /** 兼容未携带模型版本的旧调用方/测试；版本缺失时保持 null，不伪造。 */
    public ImportAnalysisAiResult(String summary, List<String> emergingSkills,
                                  List<MatchedSkillPoint> matchedSkillPoints,
                                  Double confidencePct, Double confidenceBenchmarkGapPp,
                                  List<SkillHeatChange> skillChanges,
                                  String jobStandardizationDetail,
                                  String skillExtractionDetail, String heatAnalysisDetail,
                                  String trendPredictionDetail) {
        this(summary, emergingSkills, matchedSkillPoints, confidencePct,
                confidenceBenchmarkGapPp, skillChanges, jobStandardizationDetail,
                skillExtractionDetail, heatAnalysisDetail, trendPredictionDetail, null);
    }

    /** 岗位命中的课程已有技能点（名称必须与课程技能点快照一致）。 */
    public record MatchedSkillPoint(String pointName, String courseName, String evidence) {
    }

    /** 技能热度相对上期的增长率（百分比数值）。 */
    public record SkillHeatChange(String skillName, Double growthPct) {
    }
}
