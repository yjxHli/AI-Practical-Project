package com.xjy.ai.model;

import java.util.List;

/**
 * AI 标准建议输出（按标准提示词原样）：类型/优先级/标题/描述/依据说明。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 SuggestionPromptVO。
 */
public record SuggestionPromptVO(String recommendedType, String level, String title, String desc,
                                 List<String> accordingTo) {
}
