package com.xjy.data.service;

import com.xjy.data.mapper.TaggingResultMapper;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 标准技能标签近似匹配：名称归一（大小写/空格/标点/全半角）+ 常见别名 + 包含关系 + 编辑距离。
 * 仅在同类型（技能/工具/工程能力）标准标签中匹配，低于阈值返回 null，由调用方显式 UNMAPPED。
 * 2026-12-02 用户裁决：标准标签映射需支持语义近似匹配。
 */
@Service
public class StandardTagMatcher {

    static final int MIN_SCORE = 82;
    private static final int CONTAIN_SCORE = 88;
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("k8s", "kubernetes"),
            Map.entry("js", "javascript"),
            Map.entry("ts", "typescript"),
            Map.entry("golang", "go"),
            Map.entry("postgres", "postgresql"),
            Map.entry("nodejs", "node"),
            Map.entry("springboot", "spring"),
            Map.entry("llm", "大模型"),
            Map.entry("rag", "检索增强生成"),
            Map.entry("ai", "人工智能"));

    public Match match(String tagName, String tagType, List<TaggingResultMapper.StdTagRow> candidates) {
        if (tagName == null || tagName.isBlank() || tagType == null || candidates == null
                || candidates.isEmpty()) {
            return null;
        }
        String normalized = canonical(normalize(tagName));
        if (normalized.isEmpty()) {
            return null;
        }
        Match best = null;
        for (TaggingResultMapper.StdTagRow candidate : candidates) {
            if (candidate == null || candidate.id() == null
                    || !tagType.equals(candidate.tagType())) {
                continue;
            }
            String target = canonical(normalize(candidate.tagName()));
            if (target.isEmpty()) {
                continue;
            }
            int score = score(normalized, target);
            if (score >= MIN_SCORE && (best == null || score > best.score())) {
                best = new Match(candidate.id(), "APPROX", score);
            }
        }
        return best;
    }

    static int score(String normalized, String target) {
        if (normalized.equals(target)) {
            return 100;
        }
        int shorter = Math.min(normalized.length(), target.length());
        if (shorter >= 3 && (normalized.contains(target) || target.contains(normalized))) {
            return CONTAIN_SCORE;
        }
        int distance = levenshtein(normalized, target);
        int maxLength = Math.max(normalized.length(), target.length());
        return maxLength == 0 ? 100 : (int) Math.round((1.0 - (double) distance / maxLength) * 100);
    }

    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder(normalized.length());
        for (int index = 0; index < normalized.length(); index++) {
            char ch = normalized.charAt(index);
            if (Character.isLetterOrDigit(ch)) {
                builder.append(ch);
            }
        }
        return builder.toString();
    }

    private static String canonical(String normalized) {
        return ALIASES.getOrDefault(normalized, normalized);
    }

    private static int levenshtein(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }

    /** 近似匹配结果：标准标签 ID、映射方式（APPROX）与相似度分数。 */
    public record Match(Long stdTagId, String method, int score) {
    }
}
