package com.xjy.data.model;

import java.util.List;

/**
 * 导入任务视图（上传完成后返回，供前端人工确认；id 用于后续映射/结果接口定位任务）。
 * Implements: plan.md#3.2 /api/v1/imports/upload/{uploadId}/complete → ImportTaskVO{id,taskCode:IMP-*}；spec.md#REQ-03、AC-04。
 */
public record ImportTaskVO(long id, String taskCode, String fileName, long fileSizeBytes,
                           int totalRecords, String status,
                           List<CompanyIndustryCandidateVO> companyIndustries) {
}
