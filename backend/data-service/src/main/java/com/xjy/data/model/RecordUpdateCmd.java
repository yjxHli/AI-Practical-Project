package com.xjy.data.model;

/**
 * 数据质量管理-编辑记录命令：必填=公司名称/岗位名称/工作地点/发布日期；其余业务字段可空（null 清空）。
 * 溯源字段与标记字段不在此命令内（来源不可伪造、AI 标记不可人工修正）。
 * Implements: spec.md#REQ-57、AC-59；plan.md#3.2 /api/v1/data/records/{id}。
 */
public record RecordUpdateCmd(String companyName, String jobName, String workLocation,
                              String publishDate, String industry, String salary, String jobText,
                              String educationRequirement, String workExperience,
                              String ageRequirement, String languageRequirement, String jobType,
                              String majorRequirement, String genderRequirement,
                              String recruitmentReq, String benefits) {
}
