package com.xjy.data.model;

import java.util.List;

/**
 * 导入自动分析预览（步骤4展示，保留 spec 自动流程）：阶段状态由任务状态推导，
 * 指标口径=本批次有效记录；不可计算项显式 null/空，不伪造。
 * 外部大模型分析（aiAnalysis）在任务完成且模型可用时返回，失败通过 aiStatus/aiMessage 显式暴露。
 * Implements: spec.md#REQ-06、AC-80；plan.md#3.2 `/imports/tasks/{id}/analysis`（v3.43.0）。
 */
public record ImportAnalysisPreviewVO(
        String taskCode,
        String status,
        List<Stage> stages,
        long skillTagTotal,
        long jobCategoryCount,
        double dataQualityRate,
        String modelVersion,
        List<SkillChange> topSkills,
        AiAnalysis aiAnalysis,
        String aiStatus,
        String aiMessage,
        String aiMappingStatus,
        String aiMappingMessage) {

    /** 分析阶段：code/名称/状态（DONE/RUNNING/PENDING/FAILED）/摘要。 */
    public record Stage(String code, String name, String status, String detail) {
    }

    /** 本批次技能频次（按关联有效岗位去重计数）。 */
    public record SkillChange(String skillName, long recordCount) {
    }

    /** 外部大模型分析结果：数量类指标以库内统计为准回填。 */
    public record AiAnalysis(String summary, long newSkillCount, List<String> emergingSkills,
                             List<MatchedSkillPoint> matchedSkillPoints,
                             Double confidencePct, Double confidenceBenchmarkGapPp,
                             long newJobFamilyCount, List<SkillHeatChange> skillChanges) {
    }

    /** 岗位命中的课程已有技能点及依据。 */
    public record MatchedSkillPoint(String pointName, String courseName, String evidence) {
    }

    /** 技能热度相对上期的增长率（百分比数值）。 */
    public record SkillHeatChange(String skillName, Double growthPct) {
    }
}
