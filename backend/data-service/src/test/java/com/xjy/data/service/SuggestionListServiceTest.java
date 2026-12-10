package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionListVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T213：建议清单服务测试（AC-47）。
 * 统计卡全量口径、类型 Tab 筛选仅展示对应类型、状态/责任单位/目标年级/影响范围齐备、加载全部。
 * Implements: spec.md#REQ-47、AC-47；plan.md#3.2 `/api/v1/suggestions`。
 */
@DisplayName("SuggestionListService 建议清单（AC-47）")
class SuggestionListServiceTest {

    private final SuggestionMapper suggestionMapper = mock(SuggestionMapper.class);
    private SuggestionListService service;

    @BeforeEach
    void setUp() {
        service = new SuggestionListService(suggestionMapper,
                new SuggestionItemAssembler(new ObjectMapper()));
    }

    private static SuggestionEntity entity(long id, String type, String status) {
        SuggestionEntity entity = new SuggestionEntity();
        entity.setId(id);
        entity.setSuggestionCode("ADJ-20261130-00" + id);
        entity.setSuggestionType(type);
        entity.setPriority("高");
        entity.setDescription("建议描述" + id);
        entity.setDataTagsJson("[\"Java\"]");
        entity.setEvidenceSource("依据" + id);
        entity.setStatus(status);
        entity.setResponsibleOrg("软件学院");
        entity.setTargetGrade("2025级");
        entity.setImpactScope("软件工程专业");
        entity.setVersion(1);
        return entity;
    }

    private static final List<SuggestionEntity> ALL_ROWS = List.of(
            entity(3, "SKILL_POINT", "PENDING"),
            entity(2, "COURSE_CONTENT", "CONFIRMED"),
            entity(1, "DIRECTION", "PENDING"));

    @Test
    @DisplayName("AC-47 统计卡：建议总数与三类分布为全量口径；条目含状态/责任单位/目标年级/影响范围")
    void ac47_statsAndItems() {
        when(suggestionMapper.list(null, null)).thenReturn(ALL_ROWS);

        SuggestionListVO result = service.list(null, null, null);

        assertThat(result.stats().total()).isEqualTo(3);
        assertThat(result.stats().directionCount()).isEqualTo(1);
        assertThat(result.stats().courseContentCount()).isEqualTo(1);
        assertThat(result.stats().skillPointCount()).isEqualTo(1);
        assertThat(result.stats().highPriorityCount()).isEqualTo(3);
        assertThat(result.stats().directionNewCount()).isZero();
        assertThat(result.stats().directionOptimizeCount()).isEqualTo(1);
        assertThat(result.stats().courseNewCount()).isZero();
        assertThat(result.stats().courseRefactorCount()).isEqualTo(1);
        assertThat(result.items()).hasSize(3);
        assertThat(result.items().get(0).status()).isEqualTo("待确认");
        assertThat(result.items().get(1).status()).isEqualTo("已确认");
        assertThat(result.items().get(0).type()).isEqualTo("知识技能点");
        assertThat(result.items().get(0).owner()).isEqualTo("软件学院");
        assertThat(result.items().get(0).targetGrade()).isEqualTo("2025级");
        assertThat(result.items().get(0).impact()).isEqualTo("软件工程专业");
        assertThat(result.items().get(0).dataTags()).containsExactly("Java");
    }

    @Test
    @DisplayName("AC-47 类型 Tab 筛选：仅返回对应类型，统计卡仍为全量")
    void ac47_typeFilter() {
        when(suggestionMapper.list("SKILL_POINT", null)).thenReturn(List.of(
                entity(3, "SKILL_POINT", "PENDING")));
        when(suggestionMapper.list(null, null)).thenReturn(ALL_ROWS);

        SuggestionListVO result = service.list("skill_point", null, null);

        verify(suggestionMapper).list("SKILL_POINT", null);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).type()).isEqualTo("知识技能点");
        assertThat(result.stats().total()).isEqualTo(3);
    }

    @Test
    @DisplayName("AC-47 状态筛选：待确认/已确认与实际一致")
    void ac47_statusFilter() {
        when(suggestionMapper.list(null, "PENDING")).thenReturn(List.of(
                entity(3, "SKILL_POINT", "PENDING")));
        when(suggestionMapper.list(null, null)).thenReturn(ALL_ROWS);

        SuggestionListVO result = service.list(null, "pending", null);

        verify(suggestionMapper).list(null, "PENDING");
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).status()).isEqualTo("待确认");
    }

    @Test
    @DisplayName("REQ-47 关联报告筛选：按 reportId 查询关联建议，统计卡仍为全量")
    void reportFilter() {
        SuggestionEntity linked = entity(1, "DIRECTION", "PENDING");
        when(suggestionMapper.listByReport(9L, null, null)).thenReturn(List.of(linked));
        when(suggestionMapper.list(null, null)).thenReturn(ALL_ROWS);

        SuggestionListVO result = service.list(null, null, 9L);

        verify(suggestionMapper).listByReport(9L, null, null);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).id()).isEqualTo(1L);
        assertThat(result.stats().total()).isEqualTo(3);
    }

    @Test
    @DisplayName("AC-47 非法类型/状态：显式 400，不查询清单")
    void ac47_invalidFilterRejected() {
        assertThatThrownBy(() -> service.list("OTHER", null, null))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.list(null, "DONE", null))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(suggestionMapper, never()).list(any(), any());
    }
}
