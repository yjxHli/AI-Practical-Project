package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.mapper.TagMappingMapper;
import com.xjy.data.model.TagMappingCommand;
import com.xjy.data.model.UnmappedTagVO;
import com.xjy.data.stats.DashboardCache;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 标签映射与校正：未映射显式标记；数据分析员校正结果为准（MANUAL/MAPPED）并保留校正记录；
 * 原始/抽取标签原文保留在 job_tag，校正只改映射（INV-03、AC-09/AC-10）。
 * Implements: spec.md#REQ-08、AC-09、AC-10、INV-03；
 * plan.md#3.2 /api/v1/skill-tags/unmapped、/api/v1/skill-tags/mappings/correct；
 * db-design.md#TABLE-19、TABLE-21、TABLE-22。
 */
@Service
public class TagMappingService {

    private static final String MAP_STATUS_UNMAPPED = "UNMAPPED";

    private final TagMappingMapper tagMappingMapper;
    private final SkillTagMapper skillTagMapper;
    private final DashboardCache dashboardCache;
    private final ObjectMapper objectMapper;

    public TagMappingService(TagMappingMapper tagMappingMapper, SkillTagMapper skillTagMapper,
                             DashboardCache dashboardCache, ObjectMapper objectMapper) {
        this.tagMappingMapper = tagMappingMapper;
        this.skillTagMapper = skillTagMapper;
        this.dashboardCache = dashboardCache;
        this.objectMapper = objectMapper;
    }

    public List<UnmappedTagVO> listUnmapped() {
        return tagMappingMapper.findUnmapped().stream()
                .map(row -> new UnmappedTagVO(row.jobTagId(), row.jobId(), row.tagName(),
                        row.tagType(), row.tagSource(), MAP_STATUS_UNMAPPED))
                .toList();
    }

    @Transactional
    public void correct(TagMappingCommand command, String operator) {
        if (operator == null || operator.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "缺少操作人（X-User-Id）");
        }
        if (command == null || command.tagId() == null || command.standardTagId() == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "校正参数不能为空：tagId/standardTagId");
        }
        TagMappingMapper.MappingRow mapping = tagMappingMapper.findMappingByJobTagId(command.tagId());
        if (mapping == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "标签映射不存在: " + command.tagId());
        }
        if (skillTagMapper.findById(command.standardTagId()) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "标准技能标签不存在: " + command.standardTagId());
        }
        if (tagMappingMapper.correctMapping(command.tagId(), command.standardTagId(),
                operator.trim()) != 1) {
            throw new ApiException(ErrorCode.CONFLICT, "标签映射校正失败: " + command.tagId());
        }
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("jobTagId", mapping.jobTagId());
        record.put("tagName", mapping.tagName());
        record.put("previousStdTagId", mapping.stdTagId());
        record.put("previousMapStatus", mapping.mapStatus());
        record.put("standardTagId", command.standardTagId());
        tagMappingMapper.insertCorrectionLog(command.standardTagId(), serialize(record),
                operator.trim());
        dashboardCache.invalidate();
    }

    private String serialize(Map<String, Object> record) {
        try {
            return objectMapper.writeValueAsString(record);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("标签校正记录序列化失败", ex);
        }
    }
}
