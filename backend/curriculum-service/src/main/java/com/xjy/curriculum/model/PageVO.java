package com.xjy.curriculum.model;

import java.util.List;

/**
 * 分页结果（课程体系列表等）。
 * Implements: plan.md#3.2 Page&lt;CourseSystemVO&gt;。
 */
public record PageVO<T>(List<T> records, long total) {
}
