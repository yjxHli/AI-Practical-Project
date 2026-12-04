package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionItemVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * T211：采纳建议测试（AC-26/INV-05/UH-15）。
 * 采纳仅改变该条建议状态（不写课程数据）；未采纳/已归档不流转；并发采纳后到者 409。
 * Implements: spec.md#REQ-21、AC-26、INV-05；plan.md#1.2 UH-15。
 */
@DisplayName("SuggestionAdoptService 采纳建议（AC-26/INV-05）")
class SuggestionAdoptServiceTest {

    private final SuggestionMapper suggestionMapper = mock(SuggestionMapper.class);
    private SuggestionAdoptService service;

    @BeforeEach
    void setUp() {
        service = new SuggestionAdoptService(suggestionMapper,
                new SuggestionItemAssembler(new ObjectMapper()));
    }

    private static SuggestionEntity pending() {
        SuggestionEntity entity = new SuggestionEntity();
        entity.setId(1L);
        entity.setSuggestionCode("ADJ-20261130-001");
        entity.setSuggestionType("SKILL_POINT");
        entity.setPriority("高");
        entity.setDescription("新增技能点：Java");
        entity.setDataTagsJson("[\"Java\"]");
        entity.setEvidenceSource("岗位技能需求：Java（10 个有效职位）");
        entity.setConfidencePct(new BigDecimal("80.00"));
        entity.setStatus("PENDING");
        entity.setResponsibleOrg("软件学院");
        entity.setTargetGrade("2025级");
        entity.setImpactScope("软件工程专业");
        entity.setVersion(1);
        return entity;
    }

    @Test
    @DisplayName("AC-26 采纳建议仅改状态为已确认且版本递增（INV-05：不触达课程数据）")
    void ac26_adoptOnlyChangesStatus() {
        SuggestionEntity entity = pending();
        when(suggestionMapper.findById(1L)).thenReturn(entity);
        when(suggestionMapper.adopt(1L, 1)).thenReturn(1);

        SuggestionItemVO item = service.adopt(1L);

        verify(suggestionMapper).findById(1L);
        verify(suggestionMapper).adopt(1L, 1);
        // 仅建议表读写，无任何课程库写路径（INV-05）
        verifyNoMoreInteractions(suggestionMapper);
        assertThat(item.status()).isEqualTo("已确认");
        assertThat(item.type()).isEqualTo("知识技能点");
        assertThat(item.adjNo()).isEqualTo("ADJ-20261130-001");
        assertThat(item.version()).isEqualTo(2);
        assertThat(item.dataTags()).containsExactly("Java");
        assertThat(item.confidence()).isEqualByComparingTo("80.00");
        assertThat(item.owner()).isEqualTo("软件学院");
        assertThat(item.targetGrade()).isEqualTo("2025级");
        assertThat(item.impact()).isEqualTo("软件工程专业");
    }

    @Test
    @DisplayName("UH-15 并发采纳同一建议：乐观锁版本冲突显式 409")
    void uh15_concurrentAdoptConflict() {
        when(suggestionMapper.findById(1L)).thenReturn(pending());
        when(suggestionMapper.adopt(1L, 1)).thenReturn(0);

        assertThatThrownBy(() -> service.adopt(1L))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("AC-26 已确认/归档参考的建议不可再次流转")
    void ac26_nonPendingNotAdoptable() {
        SuggestionEntity archived = pending();
        archived.setStatus("ARCHIVED");
        when(suggestionMapper.findById(2L)).thenReturn(archived);

        assertThatThrownBy(() -> service.adopt(2L))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        verify(suggestionMapper, never()).adopt(2L, 1);
    }

    @Test
    @DisplayName("AC-26 建议不存在：显式 404")
    void ac26_missingSuggestion() {
        when(suggestionMapper.findById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.adopt(9L))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}
