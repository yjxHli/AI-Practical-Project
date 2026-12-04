package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.EvidenceVO;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T215：建议依据查看测试（AC-48）。
 * 展示依据说明与数据依据；数据标签/置信度如已补充则展示；缺失不伪造；不存在 404。
 * Implements: spec.md#REQ-48、AC-48；plan.md#3.2 `/suggestions/{id}/evidence`。
 */
@DisplayName("SuggestionEvidenceService 查看依据（AC-48）")
class SuggestionEvidenceServiceTest {

    private final SuggestionMapper suggestionMapper = mock(SuggestionMapper.class);
    private SuggestionEvidenceService service;

    @BeforeEach
    void setUp() {
        service = new SuggestionEvidenceService(suggestionMapper,
                new SuggestionItemAssembler(new ObjectMapper()));
    }

    private static SuggestionEntity entity() {
        SuggestionEntity entity = new SuggestionEntity();
        entity.setId(1L);
        entity.setSuggestionCode("ADJ-20261130-001");
        entity.setDescription("新增技能点：Java");
        entity.setEvidenceSource("岗位技能需求：Java（10 个有效职位）；课程技能快照未包含该标准技能标签");
        entity.setDataTagsJson("[\"Java\",\"Spring\"]");
        entity.setConfidencePct(new BigDecimal("80.00"));
        return entity;
    }

    @Test
    @DisplayName("AC-48 依据说明拆分为多条 + 数据依据标签 + 置信度")
    void ac48_returnsEvidence() {
        when(suggestionMapper.findById(1L)).thenReturn(entity());

        EvidenceVO evidence = service.evidence(1L);

        assertThat(evidence.adjNo()).isEqualTo("ADJ-20261130-001");
        assertThat(evidence.description()).isEqualTo("新增技能点：Java");
        assertThat(evidence.accordingTo()).hasSize(2);
        assertThat(evidence.accordingTo().get(0)).contains("岗位技能需求：Java");
        assertThat(evidence.accordingTo().get(1)).contains("课程技能快照未包含");
        assertThat(evidence.dataTags()).containsExactly("Java", "Spring");
        assertThat(evidence.confidence()).isEqualByComparingTo("80.00");
    }

    @Test
    @DisplayName("AC-48 数据标签/置信度未补充：空集合与 null，不伪造")
    void ac48_optionalFieldsAbsent() {
        SuggestionEntity bare = entity();
        bare.setDataTagsJson(null);
        bare.setConfidencePct(null);
        bare.setEvidenceSource(null);
        when(suggestionMapper.findById(2L)).thenReturn(bare);

        EvidenceVO evidence = service.evidence(2L);

        assertThat(evidence.accordingTo()).isEmpty();
        assertThat(evidence.dataTags()).isEmpty();
        assertThat(evidence.confidence()).isNull();
    }

    @Test
    @DisplayName("AC-48 建议不存在：显式 404")
    void ac48_missingSuggestion() {
        when(suggestionMapper.findById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.evidence(9L))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}
