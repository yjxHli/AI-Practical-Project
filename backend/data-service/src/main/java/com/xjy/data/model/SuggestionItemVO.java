package com.xjy.data.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * 建议条目展示契约（清单/采纳/洞察转建议）：主键 id（采纳定位）、编号/类型/优先级/描述/数据标签/依据/置信度/状态/责任单位/目标年级/影响范围/版本。
 * Implements: spec.md#REQ-20、REQ-21、REQ-47、AC-26；plan.md#3.2 SuggestionItemVO（v3.40.0 补 id）。
 */
public record SuggestionItemVO(long id, String adjNo, String type, String priority, String description,
                               List<String> dataTags, String source, BigDecimal confidence,
                               String status, String owner, String targetGrade, String impact,
                               int version) {
}
