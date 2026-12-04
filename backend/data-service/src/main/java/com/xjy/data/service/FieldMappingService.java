package com.xjy.data.service;

import com.xjy.data.config.ImportProperties;
import com.xjy.data.model.MappingRuleVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 字段映射预匹配编排（缓存优先）：缓存字段直接复用（source=CACHE），仅未缓存字段调用 AI 预映射（source=AI 带置信度）；
 * AI 不可用或结果不完整时转人工全量映射并显式暴露诊断（UH-04）；缓存仅在人工确认后写入（R-03 防误映射放大）。
 * Implements: spec.md#REQ-04、AC-04、AC-77、R-03；plan.md#5.2 ⑤ 字段映射缓存优先。
 */
@Service
public class FieldMappingService {

    private static final String CACHE_KEY_PREFIX = "import:mapping:";
    private static final int CACHE_CONFIDENCE = 100;
    private static final String SOURCE_CACHE = "CACHE";
    private static final String SOURCE_ALIAS = "ALIAS";
    private static final String SOURCE_MANUAL = "MANUAL";

    private final StringRedisTemplate redisTemplate;
    private final ImportProperties importProperties;
    private final MappingSuggestionClient suggestionClient;

    public FieldMappingService(StringRedisTemplate redisTemplate, ImportProperties importProperties,
                               MappingSuggestionClient suggestionClient) {
        this.redisTemplate = redisTemplate;
        this.importProperties = importProperties;
        this.suggestionClient = suggestionClient;
    }

    /**
     * 预匹配表头：返回可直接展示/人工确认的规则集；缓存命中字段不调用 AI。
     */
    public PreMappingResult premap(List<String> headers, List<String> firstRow) {
        if (headers == null || headers.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件表头为空，无法执行字段预映射");
        }
        List<MappingRuleVO> rules = new ArrayList<>();
        List<String> uncachedHeaders = new ArrayList<>();
        for (String header : headers) {
            String cachedTarget = redisTemplate.opsForValue().get(cacheKey(header));
            if (cachedTarget != null && !cachedTarget.isBlank()) {
                rules.add(new MappingRuleVO(header, cachedTarget, CACHE_CONFIDENCE,
                        SOURCE_CACHE, "缓存复用（人工已确认）", false));
                continue;
            }
            // A~G 来源表别名（岗位/待遇/发布时间/所在城市等）直接视为已映射，无需人工确认（T311）。
            String aliasTarget = ImportFileParser.resolveHeaderAlias(header);
            if (aliasTarget != null) {
                rules.add(new MappingRuleVO(header, aliasTarget, CACHE_CONFIDENCE,
                        SOURCE_ALIAS, "别名预匹配（A~G 来源表）", false));
                continue;
            }
            uncachedHeaders.add(header);
        }
        if (uncachedHeaders.isEmpty()) {
            return new PreMappingResult(rules, false, null);
        }
        try {
            List<MappingRuleVO> suggestions = suggestionClient.suggest(uncachedHeaders, firstRow);
            if (suggestions == null || suggestions.size() != uncachedHeaders.size()) {
                throw new IllegalStateException("AI 预映射结果不完整");
            }
            rules.addAll(suggestions);
            boolean needConfirm = suggestions.stream().anyMatch(MappingRuleVO::needConfirm);
            return new PreMappingResult(rules, needConfirm, null);
        } catch (RuntimeException ex) {
            for (String header : uncachedHeaders) {
                rules.add(new MappingRuleVO(header, null, null, SOURCE_MANUAL, null, true));
            }
            return new PreMappingResult(rules, true, "AI 预映射失败，已转人工全量映射：" + ex.getMessage());
        }
    }

    /** 人工确认后写入映射缓存（带过期策略）；未确认的缓存复用不会自动回写。 */
    public void cacheMapping(String sourceCol, String targetField) {
        if (sourceCol == null || sourceCol.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "源字段名不能为空");
        }
        if (targetField == null || targetField.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "目标字段不能为空");
        }
        redisTemplate.opsForValue()
                .set(cacheKey(sourceCol), targetField, importProperties.getMappingCacheTtl());
    }

    private static String cacheKey(String header) {
        return CACHE_KEY_PREFIX + (header == null ? "" : header.trim());
    }

    /** 预匹配结果：needConfirm=true 表示存在需要人工确认的字段。 */
    public record PreMappingResult(List<MappingRuleVO> rules, boolean needConfirm, String errorMessage) {
    }

    /** AI 预映射端口（由 ai-service OpenFeign 客户端 + 适配层实现，见 T079）。 */
    @FunctionalInterface
    public interface MappingSuggestionClient {
        List<MappingRuleVO> suggest(List<String> headers, List<String> firstRow);
    }
}
