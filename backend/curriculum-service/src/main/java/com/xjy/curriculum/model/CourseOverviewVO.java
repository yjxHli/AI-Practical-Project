package com.xjy.curriculum.model;

import java.util.List;

/**
 * 课程体系概览（方案 A）：体系信息 + 指标卡 + 知识图谱覆盖率（OPEN-07）。
 * 覆盖方向/最近更新/本版新增因数据模型暂无字段，显式返回 null（不伪造）。
 * Implements: spec.md#REQ-52、AC-52；plan.md#3.2 CourseOverviewVO。
 */
public record CourseOverviewVO(
    Long courseSystemId,
    String majorName,
    String academicYear,
    String versionNo,
    String remark,
    String coverageDirection,
    String lastUpdated,
    long courseTotal,
    List<CatalogCountVO> coursesByCatalog,
    long skillPointTotal,
    Long newSkillPointsInVersion,
    long pendingUpdateSkillPointCount,
    long highPriorityPendingCount,
    Double knowledgeGraphCoveragePercent,
    long coveredIndustryTagCount,
    long industryTagTotal) {

    /** 课程目录计数（CORE/DIRECTION/PRACTICE 全部返回，无课程为 0）。 */
    public record CatalogCountVO(String catalog, String label, long count) {
    }
}
