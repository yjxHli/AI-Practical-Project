package com.xjy.data.service;

import com.xjy.data.model.MappingRuleVO;
import com.xjy.data.model.MappingSuggestionVO;
import com.xjy.web.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T074：ai-service 标准预映射输出适配测试（level% → 置信度、status 待映射 → needConfirm、matchType → suggestion）。
 * Implements: spec.md#REQ-04、AC-78；plan.md#3.2 MappingSuggestionVO。
 */
class MappingSuggestionAdapterTest {

    private final MappingSuggestionAdapter adapter = new MappingSuggestionAdapter();

    @Test
    @DisplayName("AC-78 标准输出适配：89% 转置信度 89，matchType 转建议文案，字段名沿用固定拼写")
    void ac78_standardSuggestionAdapted() {
        MappingSuggestionVO suggestion =
                new MappingSuggestionVO("行业", "industry", "互联网", "同义匹配", "89%", "已映射");

        MappingRuleVO rule = adapter.toRule(suggestion);

        assertThat(rule).isEqualTo(new MappingRuleVO("行业", "industry", 89, "AI", "同义匹配", false));
    }

    @Test
    @DisplayName("AC-78 status=待映射：needConfirm=true 且目标字段为空，置信度照常展示")
    void ac78_pendingMappingNeedsConfirm() {
        MappingSuggestionVO suggestion =
                new MappingSuggestionVO("行业", null, null, "无匹配", "45%", "待映射");

        MappingRuleVO rule = adapter.toRule(suggestion);

        assertThat(rule.needConfirm()).isTrue();
        assertThat(rule.confidence()).isEqualTo(45);
        assertThat(rule.targetField()).isNull();
        assertThat(rule.suggestion()).isEqualTo("无匹配");
    }

    @Test
    @DisplayName("AC-78 level 缺失或非数值：置信度为空，不臆造数值")
    void ac78_invalidLevelConfidenceNull() {
        MappingRuleVO missing = adapter.toRule(
                new MappingSuggestionVO("行业", "industry", null, "精确匹配", null, "已映射"));
        MappingRuleVO nonNumeric = adapter.toRule(
                new MappingSuggestionVO("行业", "industry", null, "精确匹配", "高", "已映射"));

        assertThat(missing.confidence()).isNull();
        assertThat(nonNumeric.confidence()).isNull();
    }

    @Test
    @DisplayName("AC-78 mappingField 缺失：显式拒绝，不产生匿名映射规则")
    void ac78_missingMappingFieldRejected() {
        assertThatThrownBy(() -> adapter.toRule(
                new MappingSuggestionVO(" ", "industry", null, "精确匹配", "89%", "已映射")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("mappingField");
    }
}
