package com.xjy.data.model;

import java.util.List;

/**
 * 建议生成命令：目标课程体系（学年+版本）、分析依据周期、建议范围、补充说明。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/api/v1/suggestions/pre-check`。
 */
public record SuggestionGenCmd(String academicYear, String versionNo, String periodType,
                               String periodValue, List<String> scopes, String remark) {
}
