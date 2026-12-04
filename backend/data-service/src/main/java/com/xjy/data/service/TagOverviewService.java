package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.mapper.TagOverviewMapper;
import com.xjy.data.model.TagOverviewVO;
import com.xjy.data.model.TagVersionVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 标签体系概览与变更版本记录：概览按独立分类统计项数与占比，口径与标签列表一致（全部标准标签）。
 * Implements: spec.md#REQ-07；plan.md#3.2 /api/v1/skill-tags/overview、/{id}/versions；
 * db-design.md#TABLE-20、TABLE-22。
 */
@Service
public class TagOverviewService {

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final TagOverviewMapper tagOverviewMapper;
    private final SkillTagMapper skillTagMapper;
    private final ObjectMapper objectMapper;

    public TagOverviewService(TagOverviewMapper tagOverviewMapper, SkillTagMapper skillTagMapper,
                              ObjectMapper objectMapper) {
        this.tagOverviewMapper = tagOverviewMapper;
        this.skillTagMapper = skillTagMapper;
        this.objectMapper = objectMapper;
    }

    public TagOverviewVO overview() {
        List<TagOverviewMapper.CategoryCountRow> rows = tagOverviewMapper.countByCategory();
        long totalTags = rows.stream().mapToLong(TagOverviewMapper.CategoryCountRow::tagCount).sum();
        List<TagOverviewVO.CategoryCount> categories = rows.stream()
                .map(row -> new TagOverviewVO.CategoryCount(row.category(), row.tagCount(),
                        ratio(row.tagCount(), totalTags)))
                .toList();
        return new TagOverviewVO(totalTags, categories);
    }

    public List<TagVersionVO> versions(long tagId) {
        if (skillTagMapper.findById(tagId) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "技能标签不存在: " + tagId);
        }
        return tagOverviewMapper.findVersions(tagId).stream()
                .map(row -> new TagVersionVO(row.id(), row.changeType(), row.mergedFromTagId(),
                        row.mergedToTagId(), parse(row.payloadJson()), row.operator(),
                        row.createdAt() == null ? null : row.createdAt().format(TIME_FORMATTER)))
                .toList();
    }

    private static double ratio(long count, long total) {
        return total == 0 ? 0.0 : Math.round(count * 1000.0 / total) / 10.0;
    }

    private JsonNode parse(String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank()) {
            return objectMapper.nullNode();
        }
        try {
            return objectMapper.readTree(payloadJson);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("标签版本记录 payload_json 解析失败", ex);
        }
    }
}
