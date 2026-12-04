package com.xjy.data.model;

import java.util.List;

/**
 * 岗位分页列表项（结果面板）：岗位名称/城市/月薪/原始技能标签/校验是否通过。
 * Implements: plan.md#3.2 JobBriefVO；spec.md#AC-80。
 */
public record JobBriefVO(String jobName, String city, String salary,
                         List<String> rawTags, boolean validated) {
}
