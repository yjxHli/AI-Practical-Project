package com.xjy.data.service;

import com.xjy.data.client.AiClient;
import com.xjy.data.mapper.TagMappingMapper;
import com.xjy.data.model.SkillTagMappingAiRequest;
import com.xjy.data.model.SkillTagMappingAiResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 导入分析阶段技能标签 AI 自动映射：对本批次仍为 UNMAPPED 的标签调用 ai-service，
 * 置信度 ≥ 0.7 且标准标签在候选内时落位 MAPPED/AI；否则保留 UNMAPPED 由人工兜底。
 * INV-03：只更新 tag_mapping，不修改 job_tag 原文；模型失败不阻断导入与分析，日志留痕并显式提示。
 * Implements: spec.md#REQ-08、AC-10；plan.md#3.2 /internal/ai/map-skill-tags。
 */
@Service
public class ImportTagAiMappingService {

    private static final Logger log = LoggerFactory.getLogger(ImportTagAiMappingService.class);

    static final String STATUS_SUCCESS = "SUCCESS";
    static final String STATUS_SKIPPED = "SKIPPED";
    static final String STATUS_UNAVAILABLE = "UNAVAILABLE";
    /** 自动映射置信度阈值：低于阈值保留 UNMAPPED，避免低置信映射污染统计。 */
    static final double MIN_CONFIDENCE = 0.7;
    /** 单批次送入模型的最大标签数与候选数（控制提示词体积与响应时延）。 */
    static final int TAG_LIMIT = 30;
    static final int CANDIDATE_LIMIT = 100;

    private final TagMappingMapper tagMappingMapper;
    private final AiClient aiClient;

    public ImportTagAiMappingService(TagMappingMapper tagMappingMapper, AiClient aiClient) {
        this.tagMappingMapper = tagMappingMapper;
        this.aiClient = aiClient;
    }

    /** 执行本批次未映射标签的 AI 自动映射；任何异常均不抛出，仅显式返回状态并保留 UNMAPPED。 */
    public MappingOutcome apply(long taskId, String taskCode) {
        List<TagMappingMapper.UnmappedTagRow> unmapped =
                tagMappingMapper.findUnmappedTagsByTask(taskId, TAG_LIMIT);
        if (unmapped == null || unmapped.isEmpty()) {
            return new MappingOutcome(STATUS_SKIPPED, "本批次无待映射标签");
        }
        List<String> tagTypes = new ArrayList<>(unmapped.stream()
                .map(TagMappingMapper.UnmappedTagRow::tagType).distinct().toList());
        List<TagMappingMapper.StdTagCandidateRow> candidates =
                tagMappingMapper.listCandidateStdTags(tagTypes, CANDIDATE_LIMIT);
        if (candidates == null || candidates.isEmpty()) {
            return new MappingOutcome(STATUS_UNAVAILABLE,
                    "无可用标准标签候选，保留 UNMAPPED 待人工校正");
        }
        try {
            List<SkillTagMappingAiResult> results = aiClient.mapSkillTags(
                    new SkillTagMappingAiRequest(toTags(unmapped), toCandidates(candidates)));
            if (results == null) {
                throw new IllegalStateException("ai-service 标签自动映射返回空响应");
            }
            Map<String, SkillTagMappingAiResult> byName = new LinkedHashMap<>();
            for (SkillTagMappingAiResult result : results) {
                if (result != null && result.tagName() != null && !result.tagName().isBlank()) {
                    byName.putIfAbsent(result.tagName().trim(), result);
                }
            }
            Set<Long> candidateIds = new LinkedHashSet<>();
            for (TagMappingMapper.StdTagCandidateRow candidate : candidates) {
                candidateIds.add(candidate.id());
            }
            int mapped = 0;
            for (TagMappingMapper.UnmappedTagRow tag : unmapped) {
                SkillTagMappingAiResult result = byName.get(tag.tagName());
                if (result == null || result.standardTagId() == null
                        || !candidateIds.contains(result.standardTagId())
                        || result.confidence() == null
                        || result.confidence() < MIN_CONFIDENCE) {
                    continue;
                }
                mapped += tagMappingMapper.markMappedByTask(taskId, tag.tagName(), tag.tagType(),
                        result.standardTagId());
            }
            return new MappingOutcome(STATUS_SUCCESS, "AI 自动映射 " + mapped
                    + " 条未映射标签，其余保留 UNMAPPED 待人工校正");
        } catch (RuntimeException ex) {
            log.warn("导入阶段标签 AI 自动映射失败 taskCode={} taskId={}", taskCode, taskId, ex);
            return new MappingOutcome(STATUS_UNAVAILABLE, "AI 标签自动映射不可用："
                    + (ex.getMessage() == null ? "未知错误" : ex.getMessage())
                    + "，保留 UNMAPPED 待人工校正");
        }
    }

    private static List<SkillTagMappingAiRequest.TagItem> toTags(
            List<TagMappingMapper.UnmappedTagRow> unmapped) {
        return unmapped.stream()
                .map(tag -> new SkillTagMappingAiRequest.TagItem(tag.tagName(), tag.tagType(),
                        tag.tagName()))
                .toList();
    }

    private static List<SkillTagMappingAiRequest.StandardTagItem> toCandidates(
            List<TagMappingMapper.StdTagCandidateRow> candidates) {
        return candidates.stream()
                .map(candidate -> new SkillTagMappingAiRequest.StandardTagItem(candidate.id(),
                        candidate.tagName(), candidate.tagCode(), candidate.tagType()))
                .toList();
    }

    /** AI 自动映射结果状态：SUCCESS 已执行；SKIPPED 无待映射；UNAVAILABLE 模型/候选不可用。 */
    public record MappingOutcome(String status, String message) {
    }
}
