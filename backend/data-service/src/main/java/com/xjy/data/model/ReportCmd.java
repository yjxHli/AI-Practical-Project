package com.xjy.data.model;

import java.util.List;

/**
 * 报告编制命令：模板生成或上传附件归档，可手动关联多条专业调整建议。
 * sourceType=TEMPLATE 时 templateType/year 必填；sourceType=UPLOAD 时 fileName/fileContentBase64 必填。
 * Implements: spec.md#REQ-26、REQ-47、AC-32；plan.md#3.2 `POST /api/v1/reports`。
 */
public record ReportCmd(String reportName, String format, String versionTag, String summary,
                        String coverPeriod, Integer pageCount, String sourceType,
                        String templateType, Integer year, String fileName,
                        String fileContentBase64, List<Long> suggestionIds) {

    /** 兼容未关联建议的既有调用。 */
    public ReportCmd(String reportName, String format, String versionTag, String summary,
                     String coverPeriod, Integer pageCount, String sourceType,
                     String templateType, Integer year, String fileName,
                     String fileContentBase64) {
        this(reportName, format, versionTag, summary, coverPeriod, pageCount, sourceType,
                templateType, year, fileName, fileContentBase64, List.of());
    }
}
