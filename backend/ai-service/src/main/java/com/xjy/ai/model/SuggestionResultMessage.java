package com.xjy.ai.model;

import java.util.List;

/**
 * 建议生成结果消息（suggestion-result）：系统生成 ADJ 编号与状态，标准输出字段不丢失。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 SuggestionPromptVO、#4.4 suggestion-result。
 */
public record SuggestionResultMessage(String taskId, String status,
                                      List<SuggestionResultItem> suggestions) {

    /** 建议结果项：标准输出 + 系统生成字段（编号/状态/可空数据标签与置信度）。 */
    public record SuggestionResultItem(String adjNo, String recommendedType, String level,
                                       String title, String desc, List<String> accordingTo,
                                       List<String> dataTags, String confidence, String status) {
    }
}
