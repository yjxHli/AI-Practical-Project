package com.xjy.ai.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 岗位描述压缩：只保留职责、要求、技能等关键段落，控制发送给大模型的 JD 长度。
 * 目的：降低技能抽取/AI 协同/岗位族判定的输入 token，同时保留判断所需的核心信息。
 * Implements: spec.md#REQ-09、REQ-56；plan.md#5.2 打标成本优化。
 */
public final class JobTextCompressor {

    private static final List<String> SECTION_KEYS = List.of(
            "岗位职责", "工作职责", "职位描述", "工作内容",
            "任职要求", "岗位要求", "职位要求", "技能要求",
            "技术要求", "任职资格", "岗位资格", "专业要求");

    private static final int SECTION_MAX_CHARS = 360;

    private JobTextCompressor() {
    }

    /** 压缩 JD：按关键段落截取；没有关键段落时取前 maxChars 个字符。 */
    public static String compress(String text, int maxChars) {
        if (text == null || text.isBlank() || maxChars <= 0) {
            return "";
        }
        String normalized = text.replace('\r', '\n')
                .replaceAll("[\\t\\x0B\\f]+", " ")
                .replaceAll("\\n{2,}", "\n")
                .trim();
        if (normalized.length() <= maxChars) {
            return normalized;
        }

        List<Integer> positions = new ArrayList<>();
        for (String key : SECTION_KEYS) {
            int index = normalized.indexOf(key);
            if (index >= 0) {
                positions.add(index);
            }
        }
        if (positions.isEmpty()) {
            return normalized.substring(0, maxChars);
        }
        positions.sort(Comparator.naturalOrder());

        StringBuilder result = new StringBuilder(Math.min(maxChars, normalized.length()));
        for (int index : positions) {
            int end = Math.min(normalized.length(), index + SECTION_MAX_CHARS);
            if (result.length() > 0) {
                result.append('\n');
            }
            result.append(normalized, index, end);
            if (result.length() >= maxChars) {
                break;
            }
        }
        if (result.length() == 0) {
            return normalized.substring(0, maxChars);
        }
        return result.length() <= maxChars ? result.toString() : result.substring(0, maxChars);
    }
}
