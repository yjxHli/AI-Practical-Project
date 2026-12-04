package com.xjy.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.mapper.TagPendingMapper;
import com.xjy.data.model.MergeResultVO;
import com.xjy.data.model.PendingItemVO;
import com.xjy.data.model.TagMergeCommand;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * T129：标签待处理事项测试（AI 同义词合并建议采纳后进入合并流程、低热度标签连续 3 季度提醒、季度边界）。
 * Implements: spec.md#REQ-07；plan.md#3.2 /api/v1/skill-tags/pending-items；db-design.md#TABLE-22、CK-28。
 */
class TagPendingServiceTest {

    private final TagPendingMapper pendingMapper = mock(TagPendingMapper.class);
    private final TagMergeService tagMergeService = mock(TagMergeService.class);
    private final SkillHeatCalculator heatCalculator = new SkillHeatCalculator(0.4, 0.3, 0.3);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"),
            ZoneId.of("Asia/Shanghai"));
    private TagPendingService service;

    @BeforeEach
    void setUp() {
        service = new TagPendingService(pendingMapper, tagMergeService, heatCalculator,
                objectMapper, clock, 10.0);
    }

    @Test
    @DisplayName("REQ-07 待处理事项列表：返回同义词合并建议与低热度清理提醒（PENDING）")
    void req07_listPendingItems_returnsSynonymAndLowHeatSuggestions() {
        when(pendingMapper.findPendingSuggestions()).thenReturn(List.of(
                new TagPendingMapper.SuggestionRow(11L, "SUGGESTION",
                        "{\"itemType\":\"SYNONYM_MERGE\",\"keepTagId\":1,\"mergedTagIds\":[2,3]}",
                        "PENDING"),
                new TagPendingMapper.SuggestionRow(12L, "SUGGESTION",
                        "{\"itemType\":\"LOW_HEAT_CLEAN\",\"tagIds\":[4,5],\"threshold\":10.0}",
                        "PENDING")));
        when(pendingMapper.findTagNames(anyList())).thenReturn(List.of(
                new TagPendingMapper.TagNameRow(1L, "大模型"),
                new TagPendingMapper.TagNameRow(2L, "LLM"),
                new TagPendingMapper.TagNameRow(3L, "大模型应用"),
                new TagPendingMapper.TagNameRow(4L, "低代码平台"),
                new TagPendingMapper.TagNameRow(5L, "边缘计算")));

        List<PendingItemVO> items = service.listPendingItems();

        assertThat(items).hasSize(2);
        assertThat(items.get(0).id()).isEqualTo(11L);
        assertThat(items.get(0).itemType()).isEqualTo("SYNONYM_MERGE");
        assertThat(items.get(0).keepTagId()).isEqualTo(1L);
        assertThat(items.get(0).mergedTagIds()).containsExactly(2L, 3L);
        assertThat(items.get(0).keepTagName()).isEqualTo("大模型");
        assertThat(items.get(0).mergedTagNames()).containsExactly("LLM", "大模型应用");
        assertThat(items.get(0).itemStatus()).isEqualTo("PENDING");
        assertThat(items.get(1).itemType()).isEqualTo("LOW_HEAT_CLEAN");
        assertThat(items.get(1).lowHeatTagIds()).containsExactly(4L, 5L);
        assertThat(items.get(1).lowHeatTagNames()).containsExactly("低代码平台", "边缘计算");
        verify(pendingMapper).findPendingSuggestions();
    }

    @Test
    @DisplayName("REQ-07 采纳同义词建议：进入合并流程（保留标签可在同义词组内选择），并标记已处理")
    void req07_acceptSynonymSuggestion_entersMergeFlow() {
        when(pendingMapper.findSuggestion(11L)).thenReturn(new TagPendingMapper.SuggestionRow(
                11L, "SUGGESTION",
                "{\"itemType\":\"SYNONYM_MERGE\",\"keepTagId\":1,\"mergedTagIds\":[2,3]}",
                "PENDING"));
        when(tagMergeService.merge(any(), eq("42")))
                .thenReturn(new MergeResultVO(2L, List.of(1L, 3L), 5));
        when(pendingMapper.markProcessed(11L)).thenReturn(1);

        MergeResultVO result = service.acceptSynonymMerge(11L, 2L, "42");

        assertThat(result.keepTagId()).isEqualTo(2L);
        assertThat(result.mergedTagIds()).containsExactly(1L, 3L);
        assertThat(result.affectedMappingCount()).isEqualTo(5);
        ArgumentCaptor<TagMergeCommand> captor = ArgumentCaptor.forClass(TagMergeCommand.class);
        verify(tagMergeService).merge(captor.capture(), eq("42"));
        assertThat(captor.getValue().keepTagId()).isEqualTo(2L);
        assertThat(captor.getValue().mergedTagIds()).containsExactly(1L, 3L);
        verify(pendingMapper).markProcessed(11L);
    }

    @Test
    @DisplayName("REQ-07 采纳校验：保留标签必须属于建议同义词组，非待处理/非合并建议显式拒绝")
    void req07_accept_rejectsInvalidSuggestion() {
        when(pendingMapper.findSuggestion(11L)).thenReturn(new TagPendingMapper.SuggestionRow(
                11L, "SUGGESTION",
                "{\"itemType\":\"SYNONYM_MERGE\",\"keepTagId\":1,\"mergedTagIds\":[2,3]}",
                "PENDING"));
        when(pendingMapper.findSuggestion(12L)).thenReturn(new TagPendingMapper.SuggestionRow(
                12L, "SUGGESTION",
                "{\"itemType\":\"LOW_HEAT_CLEAN\",\"tagIds\":[4],\"threshold\":10.0}",
                "PENDING"));
        when(pendingMapper.findSuggestion(13L)).thenReturn(new TagPendingMapper.SuggestionRow(
                13L, "SUGGESTION",
                "{\"itemType\":\"SYNONYM_MERGE\",\"keepTagId\":1,\"mergedTagIds\":[2]}",
                "PROCESSED"));

        assertThatThrownBy(() -> service.acceptSynonymMerge(11L, 9L, "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.acceptSynonymMerge(12L, 4L, "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.acceptSynonymMerge(13L, 1L, "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        verify(tagMergeService, never()).merge(any(), any());
        verify(pendingMapper, never()).markProcessed(anyLong());
    }

    @Test
    @DisplayName("REQ-07 采纳校验：建议不存在显式 404，缺少保留标签/操作人显式 400")
    void req07_accept_rejectsMissingItemOrOperator() {
        when(pendingMapper.findSuggestion(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.acceptSynonymMerge(99L, 1L, "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> service.acceptSynonymMerge(99L, null, "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.acceptSynonymMerge(99L, 1L, " "))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(tagMergeService, never()).merge(any(), any());
    }

    @Test
    @DisplayName("REQ-07 低热度提醒：连续 3 个季度热度指数低于配置阈值才生成清理提醒，采纳不直接删除")
    void req07_detectLowHeatTags_threeConsecutiveQuartersBelowThreshold() {
        when(pendingMapper.findActiveTagIds()).thenReturn(List.of(1L, 2L));
        when(pendingMapper.findQuarterHeatStats(anyList(), any(), any(), any(), any()))
                .thenReturn(List.of(
                        new SkillTagMapper.TagHeatStat(1L, 0L, 0L, 0L, null),
                        new SkillTagMapper.TagHeatStat(2L, 10L, 10L, 10L, 10000.0)));
        when(pendingMapper.findQuarterBaseline(any(), any()))
                .thenReturn(new SkillTagMapper.SkillHeatBaseline(10L, 10000.0, 10L));

        int created = service.detectLowHeatTags();

        assertThat(created).isEqualTo(1);
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(pendingMapper).insertSuggestion(eq("SUGGESTION"), payload.capture(),
                eq("PENDING"), eq("SYSTEM"));
        JsonNode suggestion = read(payload.getValue());
        assertThat(suggestion.get("itemType").asText()).isEqualTo("LOW_HEAT_CLEAN");
        assertThat(suggestion.get("tagIds")).extracting(JsonNode::asLong).containsExactly(1L);
        assertThat(suggestion.get("threshold").asDouble()).isEqualTo(10.0);
        verify(pendingMapper, times(3)).findQuarterHeatStats(anyList(), any(), any(), any(), any());
        verify(tagMergeService, never()).merge(any(), any());
    }

    @Test
    @DisplayName("REQ-07 低热度提醒：无活跃标签或全部达标时不产生提醒")
    void req07_detectLowHeatTags_noSuggestionWhenNoneBelow() {
        when(pendingMapper.findActiveTagIds()).thenReturn(List.of());
        assertThat(service.detectLowHeatTags()).isZero();
        verify(pendingMapper, never()).insertSuggestion(any(), any(), any(), any());

        when(pendingMapper.findActiveTagIds()).thenReturn(List.of(2L));
        when(pendingMapper.findQuarterHeatStats(anyList(), any(), any(), any(), any()))
                .thenReturn(List.of(new SkillTagMapper.TagHeatStat(2L, 10L, 10L, 10L, 20000.0)));
        when(pendingMapper.findQuarterBaseline(any(), any()))
                .thenReturn(new SkillTagMapper.SkillHeatBaseline(10L, 10000.0, 10L));

        assertThat(service.detectLowHeatTags()).isZero();
        verify(pendingMapper, never()).insertSuggestion(any(), any(), any(), any());
    }

    @Test
    @DisplayName("REQ-07 季度边界：取最近 3 个完整季度，边界按自然季度，跨年正确回落")
    void req07_quarterBoundaries_useCompletedQuarters() {
        List<TagPendingService.QuarterWindow> quarters =
                TagPendingService.lastThreeCompletedQuarters(LocalDate.of(2026, 11, 27));

        assertThat(quarters).hasSize(3);
        assertThat(quarters.get(0).start()).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(quarters.get(0).end()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(quarters.get(0).previousStart()).isEqualTo(LocalDate.of(2025, 7, 1));
        assertThat(quarters.get(0).previousEnd()).isEqualTo(LocalDate.of(2025, 10, 1));
        assertThat(quarters.get(2).start()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(quarters.get(2).end()).isEqualTo(LocalDate.of(2026, 4, 1));

        List<TagPendingService.QuarterWindow> crossYear =
                TagPendingService.lastThreeCompletedQuarters(LocalDate.of(2026, 1, 5));
        assertThat(crossYear.get(0).start()).isEqualTo(LocalDate.of(2025, 10, 1));
        assertThat(crossYear.get(0).end()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(crossYear.get(2).start()).isEqualTo(LocalDate.of(2025, 4, 1));
        assertThat(crossYear.get(2).end()).isEqualTo(LocalDate.of(2025, 7, 1));
    }

    @Test
    @DisplayName("REQ-07 待处理列表：无建议时返回空列表，不额外查询")
    void req07_listPendingItems_empty() {
        when(pendingMapper.findPendingSuggestions()).thenReturn(List.of());

        assertThat(service.listPendingItems()).isEmpty();
        verifyNoInteractions(tagMergeService);
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
