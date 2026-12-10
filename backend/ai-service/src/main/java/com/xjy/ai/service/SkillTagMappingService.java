package com.xjy.ai.service;

import com.xjy.ai.client.ModelHttpClient;
import com.xjy.ai.model.AiTaskKind;
import com.xjy.ai.model.SkillTagMappingRequest;
import com.xjy.ai.model.SkillTagMappingVO;
import com.xjy.ai.mq.TaggingModelClient;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 导入阶段技能标签 AI 自动映射：把未映射原始标签与标准标签候选交给外部大模型，
 * 返回每个标签的标准标签 id 与 0~1 置信度；模型不可用/解析失败显式 503（不返回空集合冒充成功），
 * 由 data-service 保留 UNMAPPED 并转人工兜底。INV-03：只产出映射建议，不改动 job_tag 原文。
 * Implements: spec.md#REQ-08、AC-10；plan.md#3.2 /internal/ai/map-skill-tags。
 */
@Service
public class SkillTagMappingService {

    private static final int TAG_LIMIT = 100;
    private static final int CANDIDATE_LIMIT = 300;

    private final ModelRouteService modelRouteService;
    private final ModelHttpClient modelHttpClient;
    private final QuotaGuard quotaGuard;

    public SkillTagMappingService(ModelRouteService modelRouteService,
                                  ModelHttpClient modelHttpClient, QuotaGuard quotaGuard) {
        this.modelRouteService = modelRouteService;
        this.modelHttpClient = modelHttpClient;
        this.quotaGuard = quotaGuard;
    }

    public List<SkillTagMappingVO> mapSkillTags(SkillTagMappingRequest request) {
        if (request == null || request.tags() == null || request.tags().isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "待映射标签不能为空");
        }
        if (request.candidates() == null || request.candidates().isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "标准标签候选不能为空");
        }
        List<SkillTagMappingRequest.SkillTagItem> tags = distinctTags(request.tags());
        List<SkillTagMappingRequest.StandardTagItem> candidates = distinctCandidates(
                request.candidates());
        if (tags.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "待映射标签名不能为空");
        }

        Long selected = modelRouteService.selectModel();
        if (selected == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "未配置可用的 AI 模型，无法执行技能标签自动映射");
        }
        long modelId = selected;
        quotaGuard.checkAllowed(AiTaskKind.CORE, modelId);
        long startedAt = System.currentTimeMillis();
        try {
            TaggingModelClient.CallResult<List<ModelHttpClient.SkillTagMappingSuggestion>> result =
                    modelHttpClient.mapSkillTags(modelId, tags, candidates);
            modelRouteService.recordResult(modelId, true, System.currentTimeMillis() - startedAt);
            if (result.tokenUsage() > 0) {
                quotaGuard.recordUsage(modelId, result.tokenUsage());
            }
            List<SkillTagMappingVO> mappings = new ArrayList<>(result.value().size());
            for (ModelHttpClient.SkillTagMappingSuggestion suggestion : result.value()) {
                mappings.add(new SkillTagMappingVO(suggestion.tagName(),
                        suggestion.standardTagId(), suggestion.confidence(), suggestion.reason()));
            }
            return mappings;
        } catch (RuntimeException ex) {
            modelRouteService.recordResult(modelId, false, System.currentTimeMillis() - startedAt);
            if (ex instanceof ApiException apiException) {
                throw apiException;
            }
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "技能标签自动映射失败：" + (ex.getMessage() == null ? "未知错误"
                            : ex.getMessage()));
        }
    }

    /** 同一标签名（同类型）只映射一次，控制提示词体积。 */
    private static List<SkillTagMappingRequest.SkillTagItem> distinctTags(
            List<SkillTagMappingRequest.SkillTagItem> tags) {
        Set<String> seen = new LinkedHashSet<>();
        List<SkillTagMappingRequest.SkillTagItem> distinct = new ArrayList<>();
        for (SkillTagMappingRequest.SkillTagItem tag : tags) {
            if (tag == null || tag.tagName() == null || tag.tagName().isBlank()
                    || !seen.add(tag.tagType() + "|" + tag.tagName().trim())) {
                continue;
            }
            if (distinct.size() >= TAG_LIMIT) {
                break;
            }
            distinct.add(new SkillTagMappingRequest.SkillTagItem(tag.tagName().trim(),
                    tag.tagType(), tag.rawText()));
        }
        return distinct;
    }

    /** 候选按 id 去重并限制数量，避免提示词体积不可控。 */
    private static List<SkillTagMappingRequest.StandardTagItem> distinctCandidates(
            List<SkillTagMappingRequest.StandardTagItem> candidates) {
        Set<Long> seen = new LinkedHashSet<>();
        List<SkillTagMappingRequest.StandardTagItem> distinct = new ArrayList<>();
        for (SkillTagMappingRequest.StandardTagItem candidate : candidates) {
            if (candidate == null || candidate.id() == null || !seen.add(candidate.id())) {
                continue;
            }
            if (distinct.size() >= CANDIDATE_LIMIT) {
                break;
            }
            distinct.add(candidate);
        }
        return distinct;
    }
}
