package com.xjy.data.service;

import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionListVO;
import com.xjy.data.model.SuggestionListVO.SuggestionStats;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 建议清单：统计卡（全量总数+三类分布+优先级/新增优化细分）+ 条目列表（按类型/状态筛选，加载全部）。
 * Implements: spec.md#REQ-47、AC-47；plan.md#3.2 `/api/v1/suggestions`。
 */
@Service
public class SuggestionListService {

    private static final Set<String> TYPE_CODES = Set.of("DIRECTION", "COURSE_CONTENT",
            "SKILL_POINT");
    private static final Set<String> STATUS_CODES = Set.of("PENDING", "CONFIRMED", "ARCHIVED");

    private final SuggestionMapper suggestionMapper;
    private final SuggestionItemAssembler assembler;

    public SuggestionListService(SuggestionMapper suggestionMapper,
                                 SuggestionItemAssembler assembler) {
        this.suggestionMapper = suggestionMapper;
        this.assembler = assembler;
    }

    public SuggestionListVO list(String type, String status, Long reportId) {
        String typeCode = normalize(type, TYPE_CODES, "建议类型");
        String statusCode = normalize(status, STATUS_CODES, "建议状态");
        List<SuggestionEntity> rows = reportId == null
                ? suggestionMapper.list(typeCode, statusCode)
                : suggestionMapper.listByReport(reportId, typeCode, statusCode);
        List<SuggestionEntity> allRows = typeCode == null && statusCode == null && reportId == null
                ? rows : suggestionMapper.list(null, null);
        List<com.xjy.data.model.SuggestionItemVO> items = rows.stream()
                .map(row -> assembler.toItem(row, row.getStatus(), row.getVersion()))
                .toList();
        return new SuggestionListVO(stats(allRows), items);
    }

    /** 全量统计：总数、三类分布、高优先级与新增/优化细分（描述含“新增”视为新增）。 */
    private static SuggestionStats stats(List<SuggestionEntity> rows) {
        long direction = 0;
        long content = 0;
        long skillPoint = 0;
        long highPriority = 0;
        long directionNew = 0;
        long courseNew = 0;
        for (SuggestionEntity row : rows) {
            String type = row.getSuggestionType();
            boolean isNew = row.getDescription() != null
                    && (row.getDescription().contains("新增") || row.getDescription().contains("补充"));
            if ("高".equals(row.getPriority())) {
                highPriority++;
            }
            if ("DIRECTION".equals(type)) {
                direction++;
                if (isNew) {
                    directionNew++;
                }
            } else if ("COURSE_CONTENT".equals(type)) {
                content++;
                if (isNew) {
                    courseNew++;
                }
            } else if ("SKILL_POINT".equals(type)) {
                skillPoint++;
            }
        }
        return new SuggestionStats(rows.size(), direction, content, skillPoint, highPriority,
                directionNew, direction - directionNew, courseNew, content - courseNew);
    }

    private static String normalize(String value, Set<String> allowed, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, label + "不支持: " + value);
        }
        return normalized;
    }
}
