package com.xjy.data.model;

import java.util.List;

/**
 * 导入自动分析 AI 请求：本批次聚合统计 + 真实记录样本（岗位名/城市/薪资/岗位族/技能要求/JD 摘要）
 * + 课程已有知识技能点及关联标签，经 OpenFeign 发往 ai-service，
 * 由其基于表格内容判断岗位是否覆盖已有技能点并产出四阶段分析结论。
 * Implements: spec.md#REQ-06、REQ-56；plan.md#3.2 /internal/ai/analyze-import。
 */
public record ImportAnalysisAiRequest(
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

    /** 本批次真实记录样本（受上限约束，供大模型据此分析）。 */
    public record AnalysisSample(String jobName, String city, String salary, String jobFamily,
                                 String skillRequirement, String jobText) {
    }

    /** 课程已有知识技能点（课程/模块/技能点名称与关联技能标签）。 */
    public record CourseSkillPoint(String courseName, String moduleName, String pointName,
                                   List<String> tags) {
    }
}
