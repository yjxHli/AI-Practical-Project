package com.xjy.data.model;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 报告在线阅读：封面/目录/摘要/指标卡。
 * Implements: spec.md#REQ-58、AC-60；plan.md#3.2 ReportDetailVO。
 */
public record ReportDetailVO(Long id, String reportCode, String reportName, String format,
                             String status, String statusLabel, String versionTag,
                             String versionLabel, String summary, String coverPeriod,
                             Integer pageCount, Long fileSize, LocalDateTime generatedAt,
                             Cover cover, List<String> catalog, List<MetricCard> metricCards) {

    public record Cover(String title, String period, String version, LocalDateTime generatedAt) {
    }

    public record MetricCard(String label, String value) {
    }
}
