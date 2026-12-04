package com.xjy.data.service;

import com.xjy.data.mapper.TaggingResultMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 标准标签近似匹配测试（REQ-08，2026-12-02 用户裁决）。
 * 名称归一/别名/包含/编辑距离命中同类型标准标签；类型不一致或相似度不足返回 null。
 */
class StandardTagMatcherTest {

    private final StandardTagMatcher matcher = new StandardTagMatcher();

    private static final List<TaggingResultMapper.StdTagRow> TAGS = List.of(
            new TaggingResultMapper.StdTagRow(1L, "Java", "技能"),
            new TaggingResultMapper.StdTagRow(2L, "Kubernetes", "技能"),
            new TaggingResultMapper.StdTagRow(3L, "Git", "工具"),
            new TaggingResultMapper.StdTagRow(4L, "代码评审", "工程能力"));

    @Test
    @DisplayName("REQ-08 名称归一：大小写/空格/标点不同仍命中")
    void normalizedMatch() {
        StandardTagMatcher.Match match = matcher.match(" java ", "技能", TAGS);
        assertThat(match).isNotNull();
        assertThat(match.stdTagId()).isEqualTo(1L);
        assertThat(match.method()).isEqualTo("APPROX");
    }

    @Test
    @DisplayName("REQ-08 别名匹配：K8s 命中 Kubernetes")
    void aliasMatch() {
        StandardTagMatcher.Match match = matcher.match("K8s", "技能", TAGS);
        assertThat(match).isNotNull();
        assertThat(match.stdTagId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("REQ-08 近似匹配：拼写差异在阈值内命中")
    void approximateMatch() {
        StandardTagMatcher.Match match = matcher.match("Kubernets", "技能", TAGS);
        assertThat(match).isNotNull();
        assertThat(match.stdTagId()).isEqualTo(2L);
        assertThat(match.score()).isGreaterThanOrEqualTo(StandardTagMatcher.MIN_SCORE);
    }

    @Test
    @DisplayName("REQ-08 类型不一致不匹配")
    void typeMismatchNoMatch() {
        assertThat(matcher.match("Git", "技能", TAGS)).isNull();
    }

    @Test
    @DisplayName("REQ-08 相似度不足不匹配，交由人工或待映射处理")
    void lowSimilarityNoMatch() {
        assertThat(matcher.match("Vue", "技能", TAGS)).isNull();
    }
}
