package com.xjy.ai.model;

import java.util.List;

/**
 * 导入自动分析请求：由 data-service 汇总本批次统计、真实记录样本与课程已有技能点后传入，
 * ai-service 据此调用外部大模型，由模型基于表格内容判断岗位技能覆盖并产出四阶段分析结论。
 * Implements: spec.md#REQ-06、REQ-56、REQ-18；plan.md#3.2 /internal/ai/analyze-import。
 */
public record ImportAnalysisRequest(
        String taskCode,
        long totalRecords,
        long validRecords,
        long jobCategoryCount,
        long skillTagTotal,
        long newSkillCount,
        long newJobFamilyCount,
        double dataQualityRate,
        String modelVersion,
        List<SkillFrequency> topSkills,
        List<AnalysisSample> samples,
        List<CourseSkillPoint> courseSkillPoints) {

    /** 本批次技能频次（按关联有效岗位去重计数）。 */
    public record SkillFrequency(String skillName, long recordCount) {
    }

    /** 本批次真实记录样本（岗位/城市/薪资/岗位族/技能要求/JD 摘要）。 */
    public record AnalysisSample(String jobName, String city, String salary, String jobFamily,
                                 String skillRequirement, String jobText) {
    }

    /** 课程已有知识技能点（课程/模块/技能点名称与关联技能标签）。 */
    public record CourseSkillPoint(String courseName, String moduleName, String pointName,
                                   List<String> tags) {
    }
}
