package com.xjy.data.model;

import java.util.List;

/**
 * 技能-岗位关联响应：0-1 关联矩阵、三类关联洞察与高关联能力组合清单。
 * 矩阵系数=岗位记录中包含该技能的比例；组合关联度=Jaccard（共同岗位数÷并集岗位数）。
 * 无数据维度显式"无数据"，不伪造数值。
 * Implements: spec.md#REQ-43、AC-44；plan.md#3.2 `/api/v1/analysis/skill-job-matrix`（v3.37.0）。
 */
public record MatrixVO(
    List<SkillRef> skills,
    List<String> jobs,
    List<MatrixRow> rows,
    List<Insight> insights,
    List<AbilityCombination> combinations,
    String dataScopeLabel) {

    /** 矩阵行标签（标准技能标签）。 */
    public record SkillRef(Long tagId, String tagName) {
    }

    /** 矩阵行：values 与 jobs 列顺序一一对应，系数 0-1（2 位小数）。 */
    public record MatrixRow(Long tagId, String tagName, List<Double> values) {
    }

    /** 关联洞察：id 供后续"转建议"定位；无数据时 content="无数据"。 */
    public record Insight(String id, String type, String title, String content) {
    }

    /** 高关联能力组合：关联度 0-1，岗位覆盖为共同岗位数占有效职位总数的百分比。 */
    public record AbilityCombination(
        Long tagId1,
        Long tagId2,
        String combination,
        List<String> mainJobs,
        Double association,
        Double jobCoveragePercent,
        String level,
        String suggestion) {
    }
}
