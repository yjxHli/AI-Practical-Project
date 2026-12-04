package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 质量处理台账视图：问题类型/数据量/处理动作/处理人/时间（AC-94）。
 * Implements: spec.md#REQ-76、AC-94；db-design.md#TABLE-44。
 */
public record QualityLedgerVO(Long id, String importTaskCode, String issueType, Integer recordCount,
                              String action, String ruleCode, String handledBy,
                              LocalDateTime handledAt) {
}
