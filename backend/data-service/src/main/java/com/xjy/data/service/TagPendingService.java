package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.mapper.TagPendingMapper;
import com.xjy.data.model.MergeResultVO;
import com.xjy.data.model.PendingItemVO;
import com.xjy.data.model.TagMergeCommand;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 标签待处理事项：同义词合并建议（AI 异步产出，采纳后进入合并流程）与低热度清理提醒
 * （连续 3 个完整季度热度指数低于 Nacos 配置阈值；采纳仅进入合并流程，不直接删除标签）。
 * Implements: spec.md#REQ-07；plan.md#3.2 /api/v1/skill-tags/pending-items；
 * db-design.md#TABLE-22、CK-28、PendingItemType、PendingItemStatus。
 */
@Service
public class TagPendingService {

    private static final String CHANGE_TYPE_SUGGESTION = "SUGGESTION";
    private static final String CHANGE_TYPE_SUGGESTION_PREFIX = "SUGGESTION";
    private static final String ITEM_STATUS_PENDING = "PENDING";
    private static final String ITEM_STATUS_PROCESSED = "PROCESSED";
    private static final String ITEM_TYPE_SYNONYM_MERGE = "SYNONYM_MERGE";
    private static final String ITEM_TYPE_LOW_HEAT_CLEAN = "LOW_HEAT_CLEAN";
    private static final String SYSTEM_OPERATOR = "SYSTEM";
    private static final int LOW_HEAT_QUARTERS = 3;

    private final TagPendingMapper tagPendingMapper;
    private final TagMergeService tagMergeService;
    private final SkillHeatCalculator skillHeatCalculator;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final double lowHeatThreshold;

    public TagPendingService(TagPendingMapper tagPendingMapper, TagMergeService tagMergeService,
                             SkillHeatCalculator skillHeatCalculator, ObjectMapper objectMapper,
                             Clock clock,
                             @Value("${tag.low-heat.threshold:10.0}") double lowHeatThreshold) {
        this.tagPendingMapper = tagPendingMapper;
        this.tagMergeService = tagMergeService;
        this.skillHeatCalculator = skillHeatCalculator;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.lowHeatThreshold = lowHeatThreshold;
    }

    public List<PendingItemVO> listPendingItems() {
        return tagPendingMapper.findPendingSuggestions().stream().map(this::toVO).toList();
    }

    /**
     * 采纳同义词合并建议：保留标签须属于建议的同义词组，其余标签进入合并流程（映射重指向/版本/事件），
     * 建议行标记 PROCESSED；合并失败则整体回滚，不产生部分变更。
     */
    @Transactional
    public MergeResultVO acceptSynonymMerge(long itemId, Long keepTagId, String operator) {
        if (operator == null || operator.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "缺少操作人（X-User-Id）");
        }
        if (keepTagId == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "必须指定保留标签");
        }
        TagPendingMapper.SuggestionRow row = tagPendingMapper.findSuggestion(itemId);
        if (row == null || row.changeType() == null
                || !row.changeType().startsWith(CHANGE_TYPE_SUGGESTION_PREFIX)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "待处理事项不存在: " + itemId);
        }
        if (!ITEM_STATUS_PENDING.equals(row.itemStatus())) {
            throw new ApiException(ErrorCode.CONFLICT, "待处理事项已处理: " + itemId);
        }
        JsonNode payload = parse(row.payloadJson());
        if (!ITEM_TYPE_SYNONYM_MERGE.equals(payload.path("itemType").asText())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "该待处理事项不是同义词合并建议");
        }
        Set<Long> group = new LinkedHashSet<>();
        if (payload.hasNonNull("keepTagId")) {
            group.add(payload.get("keepTagId").asLong());
        }
        group.addAll(toLongList(payload.get("mergedTagIds")));
        if (!group.contains(keepTagId)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "保留标签必须属于建议的同义词组");
        }
        List<Long> mergedTagIds = group.stream().filter(id -> !id.equals(keepTagId)).toList();
        if (mergedTagIds.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "建议的同义词组至少需要两个标签");
        }
        MergeResultVO result = tagMergeService.merge(
                new TagMergeCommand(keepTagId, mergedTagIds), operator);
        if (tagPendingMapper.markProcessed(itemId) != 1) {
            throw new ApiException(ErrorCode.CONFLICT, "待处理事项已处理: " + itemId);
        }
        return result;
    }

    /**
     * 扫描活跃标签，连续 3 个完整季度热度指数均低于配置阈值时生成一条低热度清理提醒（SUGGESTION/PENDING）。
     * 返回本次识别出的低热度标签数；阈值为 0 或正数，由 Nacos tag.low-heat.threshold 配置。
     */
    @Transactional
    public int detectLowHeatTags() {
        List<Long> activeTagIds = tagPendingMapper.findActiveTagIds();
        if (activeTagIds.isEmpty()) {
            return 0;
        }
        List<QuarterWindow> quarters = lastThreeCompletedQuarters(LocalDate.now(clock));
        Map<Long, List<Double>> heatByTag = new HashMap<>();
        for (QuarterWindow quarter : quarters) {
            Map<Long, SkillTagMapper.TagHeatStat> stats = toStatsMap(
                    tagPendingMapper.findQuarterHeatStats(activeTagIds, quarter.start(), quarter.end(),
                            quarter.previousStart(), quarter.previousEnd()));
            SkillTagMapper.SkillHeatBaseline baseline = tagPendingMapper.findQuarterBaseline(
                    quarter.start(), quarter.end());
            long maxFreq = baseline == null ? 0 : baseline.maxFreq();
            Double overallAvgSalary = baseline == null ? null : baseline.overallAvgSalary();
            for (Long tagId : activeTagIds) {
                SkillTagMapper.TagHeatStat stat = stats.get(tagId);
                SkillHeatCalculator.Heat heat = skillHeatCalculator.compute(
                        stat == null ? 0 : stat.currentFreq(),
                        stat == null ? 0 : stat.prevFreq(),
                        stat == null ? null : stat.avgSalary(),
                        maxFreq, overallAvgSalary);
                heatByTag.computeIfAbsent(tagId, key -> new ArrayList<>()).add(heat.heatIndex());
            }
        }
        List<Long> lowHeatTagIds = activeTagIds.stream()
                .filter(tagId -> {
                    List<Double> heats = heatByTag.getOrDefault(tagId, List.of());
                    return heats.size() == LOW_HEAT_QUARTERS
                            && heats.stream().allMatch(heat -> heat < lowHeatThreshold);
                })
                .toList();
        if (lowHeatTagIds.isEmpty()) {
            return 0;
        }
        Map<String, Object> suggestion = Map.of(
                "itemType", ITEM_TYPE_LOW_HEAT_CLEAN,
                "tagIds", lowHeatTagIds,
                "threshold", lowHeatThreshold);
        tagPendingMapper.insertSuggestion(CHANGE_TYPE_SUGGESTION, serialize(suggestion),
                ITEM_STATUS_PENDING, SYSTEM_OPERATOR);
        return lowHeatTagIds.size();
    }

    /** 最近 3 个完整自然季度（不含当前未结束季度），同比区间为各自的上一年同季度。 */
    static List<QuarterWindow> lastThreeCompletedQuarters(LocalDate today) {
        int currentQuarterStartMonth = ((today.getMonthValue() - 1) / 3) * 3 + 1;
        LocalDate currentQuarterStart = LocalDate.of(today.getYear(), currentQuarterStartMonth, 1);
        List<QuarterWindow> quarters = new ArrayList<>(LOW_HEAT_QUARTERS);
        for (int index = 1; index <= LOW_HEAT_QUARTERS; index++) {
            LocalDate end = currentQuarterStart.minusMonths(3L * (index - 1));
            LocalDate start = end.minusMonths(3);
            quarters.add(new QuarterWindow(start, end, start.minusYears(1), end.minusYears(1)));
        }
        return List.copyOf(quarters);
    }

    private PendingItemVO toVO(TagPendingMapper.SuggestionRow row) {
        JsonNode payload = parse(row.payloadJson());
        Long keepTagId = payload.hasNonNull("keepTagId") ? payload.get("keepTagId").asLong() : null;
        List<Long> mergedTagIds = toLongList(payload.get("mergedTagIds"));
        List<Long> lowHeatTagIds = toLongList(payload.get("tagIds"));
        Set<Long> allIds = new LinkedHashSet<>();
        if (keepTagId != null) {
            allIds.add(keepTagId);
        }
        allIds.addAll(mergedTagIds);
        allIds.addAll(lowHeatTagIds);
        Map<Long, String> names = allIds.isEmpty() ? Map.of() : tagPendingMapper.findTagNames(
                        List.copyOf(allIds)).stream()
                .collect(java.util.stream.Collectors.toMap(
                        TagPendingMapper.TagNameRow::id,
                        TagPendingMapper.TagNameRow::tagName, (left, right) -> left));
        return new PendingItemVO(row.id(), payload.path("itemType").asText(null), keepTagId,
                mergedTagIds, lowHeatTagIds, row.itemStatus(),
                keepTagId == null ? null : names.getOrDefault(keepTagId, String.valueOf(keepTagId)),
                mergedTagIds.stream()
                        .map(id -> names.getOrDefault(id, String.valueOf(id))).toList(),
                lowHeatTagIds.stream()
                        .map(id -> names.getOrDefault(id, String.valueOf(id))).toList());
    }

    private static Map<Long, SkillTagMapper.TagHeatStat> toStatsMap(
            List<SkillTagMapper.TagHeatStat> stats) {
        Map<Long, SkillTagMapper.TagHeatStat> map = new HashMap<>();
        for (SkillTagMapper.TagHeatStat stat : stats) {
            map.put(stat.tagId(), stat);
        }
        return map;
    }

    private JsonNode parse(String payloadJson) {
        try {
            return objectMapper.readTree(payloadJson == null ? "{}" : payloadJson);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("待处理事项 payload_json 解析失败", ex);
        }
    }

    private String serialize(Map<String, Object> suggestion) {
        try {
            return objectMapper.writeValueAsString(suggestion);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("低热度清理提醒序列化失败", ex);
        }
    }

    private static List<Long> toLongList(JsonNode node) {
        if (node == null || !node.isArray()) {
            return List.of();
        }
        List<Long> values = new ArrayList<>(node.size());
        for (JsonNode item : node) {
            values.add(item.asLong());
        }
        return values;
    }

    record QuarterWindow(LocalDate start, LocalDate end, LocalDate previousStart,
                         LocalDate previousEnd) {
    }
}
