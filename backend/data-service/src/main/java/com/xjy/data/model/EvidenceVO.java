package com.xjy.data.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * 建议依据（查看依据）：依据说明、数据依据标签、模型置信度（如已补充）。
 * Implements: spec.md#REQ-48、AC-48；plan.md#3.2 `/suggestions/{id}/evidence`。
 */
public record EvidenceVO(String adjNo, String description, List<String> accordingTo,
                         List<String> dataTags, BigDecimal confidence) {
}
