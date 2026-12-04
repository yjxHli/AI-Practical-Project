package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 报告库条目（名称/格式/大小/状态/版本/生成时间）。
 * Implements: spec.md#REQ-26、REQ-58、AC-32、AC-60；plan.md#3.2 ReportVO。
 */
public record ReportVO(Long id, String reportCode, String reportName, String format,
                       String status, String statusLabel, String versionTag, String versionLabel,
                       String summary, String coverPeriod, Integer pageCount, Long fileSize,
                       LocalDateTime generatedAt) {
}
