package com.xjy.data.model;

import java.math.BigDecimal;

/**
 * 调整影响评估（方案 B）：可计算指标 + 学生/教师显式 null（无数据来源，不伪造）。
 * Implements: spec.md#REQ-50、AC-50；plan.md#3.2 `/suggestions/impact`。
 */
public record ImpactVO(long courseSystemId, String academicYear, String versionNo,
                       long affectedCourseCount, Long coveredStudentCount,
                       Long participatingTeacherCount, long newResourceCount,
                       BigDecimal skillPointAlignmentPercent,
                       BigDecimal resourceCompletenessPercent, String summaryPath) {
}
