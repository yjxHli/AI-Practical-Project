package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.SuggestionEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T241：建议结果落库测试（类型/状态归一、证据与置信度保留、非法输入显式失败）。
 * Implements: spec.md#REQ-20、AC-25、INV-05；plan.md#4.4 suggestion-result。
 */
class SuggestionResultServiceTest {

    private final SuggestionMapper suggestionMapper = mock(SuggestionMapper.class);
    private SuggestionResultService service;

    @BeforeEach
    void setUp() {
        service = new SuggestionResultService(suggestionMapper,
                new SuggestionItemAssembler(new ObjectMapper()));
    }

    @Test
    @DisplayName("AC-25 结果落库：中文类型/状态转编码，编号/优先级/描述/证据/置信度/数据标签保留")
    void ac25_persistMapsContractFields() {
        service.persist(List.of(item("ADJ-20261201-001", "知识技能点", "高优先级",
                "新增技能点：Java", "岗位需求 12 次且课程未覆盖", List.of("依据一", "依据二"),
                List.of("Java"), "88.5%", "待确认")));

        ArgumentCaptor<SuggestionEntity> captor = ArgumentCaptor.forClass(SuggestionEntity.class);
        verify(suggestionMapper).insert(captor.capture());
        SuggestionEntity entity = captor.getValue();
        assertThat(entity.getSuggestionCode()).isEqualTo("ADJ-20261201-001");
        assertThat(entity.getSuggestionType()).isEqualTo("SKILL_POINT");
        assertThat(entity.getPriority()).isEqualTo("高");
        assertThat(entity.getDescription()).isEqualTo("岗位需求 12 次且课程未覆盖");
        assertThat(entity.getEvidenceSource()).isEqualTo("依据一；依据二");
        assertThat(entity.getDataTagsJson()).isEqualTo("[\"Java\"]");
        assertThat(entity.getConfidencePct()).isEqualByComparingTo(new BigDecimal("88.5"));
        assertThat(entity.getStatus()).isEqualTo("PENDING");
        assertThat(entity.getSourceType()).isEqualTo("AI");
        assertThat(entity.getVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("AC-25 同一编号重复落库：复用既有记录并更新内容，保留已确认状态（同日重跑幂等）")
    void ac25_duplicateCodeUpdatesExistingAndKeepsStatus() {
        SuggestionEntity existing = new SuggestionEntity();
        existing.setId(99L);
        existing.setSuggestionCode("ADJ-20261201-001");
        existing.setStatus("CONFIRMED");
        existing.setVersion(3);
        when(suggestionMapper.findByCode("ADJ-20261201-001")).thenReturn(existing);

        service.persist(List.of(item("ADJ-20261201-001", "知识技能点", "高优先级",
                "新增技能点：Java", "重试后的描述", List.of("依据"), List.of("Java"), "88.5%", "待确认")));

        ArgumentCaptor<SuggestionEntity> captor = ArgumentCaptor.forClass(SuggestionEntity.class);
        verify(suggestionMapper).updateContent(captor.capture());
        verify(suggestionMapper, never()).insert(any());
        SuggestionEntity updated = captor.getValue();
        assertThat(updated.getId()).isEqualTo(99L);
        assertThat(updated.getDescription()).isEqualTo("重试后的描述");
        assertThat(updated.getStatus()).isEqualTo("CONFIRMED");
        assertThat(updated.getVersion()).isEqualTo(3);
    }

    @Test
    @DisplayName("AC-25 建议类型非法：显式失败，不写入任何建议")
    void ac25_unknownType_rejected() {
        assertThatThrownBy(() -> service.persist(List.of(item("ADJ-1", "未知类型", "高优先级",
                "标题", "描述", List.of(), List.of(), null, "待确认"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("建议类型不支持");
        verify(suggestionMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-25 缺少编号或建议为空：显式失败")
    void ac25_missingCodeOrEmpty_rejected() {
        assertThatThrownBy(() -> service.persist(List.of())).isInstanceOf(
                IllegalArgumentException.class).hasMessageContaining("缺少建议条目");
        assertThatThrownBy(() -> service.persist(List.of(item("  ", "专业方向", "中优先级",
                "标题", "描述", List.of(), List.of(), null, "待确认"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("缺少编号");
        verify(suggestionMapper, never()).insert(any());
    }

    private static SuggestionResultService.SuggestionResultItem item(
            String adjNo, String type, String level, String title, String desc,
            List<String> accordingTo, List<String> dataTags, String confidence, String status) {
        return new SuggestionResultService.SuggestionResultItem(adjNo, type, level, title, desc,
                accordingTo, dataTags, confidence, status);
    }
}
