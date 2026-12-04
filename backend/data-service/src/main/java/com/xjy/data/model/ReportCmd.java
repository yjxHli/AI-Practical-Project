package com.xjy.data.model;

/**
 * 报告编制命令：模板生成或上传附件归档。
 * sourceType=TEMPLATE 时 templateType/year 必填；sourceType=UPLOAD 时 fileName/fileContentBase64 必填。
 * Implements: spec.md#REQ-26、AC-32；plan.md#3.2 `POST /api/v1/reports`。
 */
public record ReportCmd(String reportName, String format, String versionTag, String summary,
                        String coverPeriod, Integer pageCount, String sourceType,
                        String templateType, Integer year, String fileName,
                        String fileContentBase64) {
}
