package com.xjy.data.service;

import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.SuggestionEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 建议生成结果落库：消费 suggestion-result 后按 AI 标准输出写入 adjustment_suggestion，
 * 编号/类型/状态由系统口径归一（中文类型/状态转编码），证据与数据标签保留原文。
 * 逐条校验显式失败；整批事务写入，避免部分落库（INV-05：仅写建议，不触碰课程数据）。
 * Implements: spec.md#REQ-20、AC-25；plan.md#4.4 suggestion-result；db-design.md#TABLE-24。
 */
@Service
public class SuggestionResultService {

    private static final Map<String, String> TYPE_CODES = Map.of(
            "专业方向", "DIRECTION",
            "课程内容", "COURSE_CONTENT",
            "知识技能点", "SKILL_POINT");
    private static final Map<String, String> STATUS_CODES = Map.of(
            "待确认", "PENDING",
            "已确认", "CONFIRMED",
            "归档参考", "ARCHIVED");
    private static final String STATUS_PENDING = "PENDING";
    private static final String SOURCE_AI = "AI";
    private static final int EVIDENCE_MAX_LENGTH = 500;
    private static final String EVIDENCE_SEPARATOR = "；";

    private final SuggestionMapper suggestionMapper;
    private final SuggestionItemAssembler assembler;

    public SuggestionResultService(SuggestionMapper suggestionMapper,
                                   SuggestionItemAssembler assembler) {
        this.suggestionMapper = suggestionMapper;
        this.assembler = assembler;
    }

    /** 写入一批建议并返回条数；编号缺失/类型状态非法显式失败；同编号复用既有记录。 */
    @Transactional
    public int persist(List<SuggestionResultItem> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("建议结果缺少建议条目");
        }
        for (SuggestionResultItem item : items) {
            SuggestionEntity entity = toEntity(item);
            SuggestionEntity existing = suggestionMapper.findByCode(entity.getSuggestionCode());
            if (existing == null) {
                suggestionMapper.insert(entity);
                continue;
            }
            // 同日重跑/消息重试：复用编号，仅更新内容，保留人工确认后的状态与版本（INV-05）。
            entity.setId(existing.getId());
            entity.setStatus(existing.getStatus());
            entity.setVersion(existing.getVersion());
            suggestionMapper.updateContent(entity);
        }
        return items.size();
    }

    private SuggestionEntity toEntity(SuggestionResultItem item) {
        if (item == null || item.adjNo() == null || item.adjNo().isBlank()) {
            throw new IllegalArgumentException("建议结果缺少编号 ADJ-*");
        }
        SuggestionEntity entity = new SuggestionEntity();
        entity.setSuggestionCode(item.adjNo().trim());
        entity.setSuggestionType(normalizeType(item.recommendedType(), item.adjNo()));
        entity.setPriority(normalizePriority(item.level()));
        entity.setDescription(description(item));
        entity.setDataTagsJson(assembler.toDataTagsJson(
                item.dataTags() == null ? List.of() : item.dataTags()));
        entity.setEvidenceSource(evidence(item.accordingTo()));
        entity.setConfidencePct(parseConfidence(item.confidence(), item.adjNo()));
        entity.setStatus(normalizeStatus(item.status()));
        entity.setSourceType(SOURCE_AI);
        entity.setVersion(1);
        return entity;
    }

    private static String normalizeType(String recommendedType, String adjNo) {
        if (recommendedType == null || recommendedType.isBlank()) {
            throw new IllegalArgumentException("建议类型不能为空：" + adjNo);
        }
        String trimmed = recommendedType.trim();
        String code = TYPE_CODES.getOrDefault(trimmed, trimmed);
        if (!TYPE_CODES.containsValue(code)) {
            throw new IllegalArgumentException("建议类型不支持：" + recommendedType
                    + "，编号=" + adjNo);
        }
        return code;
    }

    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return STATUS_PENDING;
        }
        String trimmed = status.trim();
        return STATUS_CODES.getOrDefault(trimmed, trimmed);
    }

    /** 按 plan 适配：priority 去“优先级”后缀（高优先级 → 高）。 */
    private static String normalizePriority(String level) {
        if (level == null || level.isBlank()) {
            return null;
        }
        String trimmed = level.trim();
        return trimmed.endsWith("优先级")
                ? trimmed.substring(0, trimmed.length() - 3) : trimmed;
    }

    /** 按 plan 适配：description 取 desc 原文；desc 为空时回退标题，避免条目无内容。 */
    private static String description(SuggestionResultItem item) {
        String desc = item.desc() == null ? "" : item.desc().trim();
        if (!desc.isEmpty()) {
            return desc;
        }
        return item.title() == null ? "" : item.title().trim();
    }

    private static String evidence(List<String> accordingTo) {
        if (accordingTo == null || accordingTo.isEmpty()) {
            return null;
        }
        String joined = String.join(EVIDENCE_SEPARATOR, accordingTo);
        return joined.length() <= EVIDENCE_MAX_LENGTH
                ? joined : joined.substring(0, EVIDENCE_MAX_LENGTH);
    }

    private static BigDecimal parseConfidence(String raw, String adjNo) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (value.endsWith("%")) {
            value = value.substring(0, value.length() - 1).trim();
        }
        BigDecimal confidence;
        try {
            confidence = new BigDecimal(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("建议置信度无法解析：" + raw + "，编号=" + adjNo, ex);
        }
        if (confidence.compareTo(BigDecimal.ZERO) < 0
                || confidence.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("建议置信度超出 0~100：" + raw + "，编号=" + adjNo);
        }
        return confidence;
    }

    /** 建议结果条目（与 ai-service SuggestionResultMessage.SuggestionResultItem 契约一致）。 */
    public record SuggestionResultItem(String adjNo, String recommendedType, String level,
                                       String title, String desc, List<String> accordingTo,
                                       List<String> dataTags, String confidence, String status) {
    }
}
