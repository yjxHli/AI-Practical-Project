package com.xjy.data.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 岗位记录视图（手工补录回显）：含来源渠道/采集导入时间/原始链接三要素（AC-95），taskId 为空表示无导入批次。
 * Implements: spec.md#REQ-75、AC-93、AC-95；db-design.md#TABLE-16（H-17）。
 */
public record RecordVO(Long id, Long taskId, String companyName, String jobName, String workCity,
                       LocalDate publishDate, String industryCategory, String sourceChannel,
                       LocalDateTime collectedAt, String sourceUrl) {
}
