package com.xjy.data.service;

import com.xjy.data.model.SuggestionGenCmd;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 建议生成命令解析与校验（预检与生成共用同一口径）。
 * 目标课程体系学年/版本必填；周期支持 QUARTER/YEAR/RECENT_4_QUARTERS（近四个季度为滚动 4 季合并）；
 * 范围仅三类且去重。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/api/v1/suggestions/**`。
 */
final class SuggestionCommands {

    private static final Set<String> SCOPE_CODES = Set.of("DIRECTION", "COURSE_CONTENT",
            "SKILL_POINT");

    private SuggestionCommands() {
    }

    static DashboardFilter toFilter(SuggestionGenCmd command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "建议生成参数不能为空");
        }
        requireText(command.academicYear(), "目标课程体系学年");
        requireText(command.versionNo(), "目标课程体系版本");
        return new DashboardFilter(DashboardFilter.parsePeriodType(command.periodType()),
                command.periodValue(), null, null, null);
    }

    static List<String> scopes(SuggestionGenCmd command) {
        List<String> raw = command == null ? null : command.scopes();
        if (raw == null || raw.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "建议范围不能为空");
        }
        LinkedHashSet<String> distinct = new LinkedHashSet<>();
        for (String scope : raw) {
            String normalized = scope == null ? null : scope.trim().toUpperCase(Locale.ROOT);
            if (normalized == null || !SCOPE_CODES.contains(normalized)) {
                throw new ApiException(ErrorCode.PARAM_INVALID,
                        "建议范围仅支持 DIRECTION/COURSE_CONTENT/SKILL_POINT: " + scope);
            }
            distinct.add(normalized);
        }
        return new ArrayList<>(distinct);
    }

    private static void requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, label + "不能为空");
        }
    }
}
