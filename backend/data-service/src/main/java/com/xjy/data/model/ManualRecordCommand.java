package com.xjy.data.model;

/**
 * 手工补录命令：必填=公司名称/岗位名称/工作地点/发布日期 + 来源渠道 + 原始链接；行业缺省按企业匹配、未匹配需人工确认。
 * Implements: spec.md#REQ-75、REQ-04/05、AC-93、AC-95（v2.24）。
 */
public record ManualRecordCommand(String companyName, String jobName, String workLocation,
                                  String publishDate, String sourceChannel, String sourceUrl,
                                  String industry, String salary, String jobText,
                                  String educationRequirement, String workExperience,
                                  String ageRequirement, String languageRequirement, String jobType,
                                  String majorRequirement, String genderRequirement,
                                  String recruitmentReq, String benefits) {
}
