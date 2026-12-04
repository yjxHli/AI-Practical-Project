package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.SkillTagEntity;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionItemVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T229：关联洞察转建议测试（AC-45）。
 * 三类洞察编号均生成一条知识技能点建议，写入建议表进入清单；无数据/非法编号显式 400。
 * Implements: spec.md#REQ-44、AC-45；plan.md#3.2 `/api/v1/analysis/insights/{id}/to-suggestion`（v3.38.0）。
 */
@DisplayName("InsightSuggestionService 关联洞察转建议（AC-45）")
class InsightSuggestionServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-30T02:00:00Z"), ZoneOffset.UTC);

    private final SuggestionMapper suggestionMapper = mock(SuggestionMapper.class);
    private final SkillTagMapper skillTagMapper = mock(SkillTagMapper.class);
    private InsightSuggestionService service;

    @BeforeEach
    void setUp() {
        service = new InsightSuggestionService(suggestionMapper, skillTagMapper,
                new SuggestionItemAssembler(new ObjectMapper()), CLOCK);
        when(suggestionMapper.countByCodePrefix("ADJ-20261130-")).thenReturn(2L);
        when(suggestionMapper.insert(any())).thenAnswer(invocation -> {
            SuggestionEntity entity = invocation.getArgument(0);
            entity.setId(42L);
            return 1;
        });
    }

    @Test
    @DisplayName("AC-45 最强技能组合洞察生成知识技能点建议并进入建议清单")
    void ac45_pairInsightGeneratesSkillPointSuggestion() {
        when(skillTagMapper.findById(1L)).thenReturn(tag(1L, "Java"));
        when(skillTagMapper.findById(2L)).thenReturn(tag(2L, "Python"));

        SuggestionItemVO item = service.toSuggestion("PAIR-1-2");

        assertThat(item.adjNo()).isEqualTo("ADJ-20261130-003");
        assertThat(item.type()).isEqualTo("知识技能点");
        assertThat(item.status()).isEqualTo("待确认");
        assertThat(item.priority()).isEqualTo("高");
        assertThat(item.description()).contains("Java + Python");
        assertThat(item.dataTags()).containsExactly("Java", "Python");

        ArgumentCaptor<SuggestionEntity> captor = ArgumentCaptor.forClass(SuggestionEntity.class);
        verify(suggestionMapper).insert(captor.capture());
        SuggestionEntity saved = captor.getValue();
        assertThat(saved.getSuggestionType()).isEqualTo("SKILL_POINT");
        assertThat(saved.getStatus()).isEqualTo("PENDING");
        assertThat(saved.getSourceType()).isEqualTo("INSIGHT");
        assertThat(saved.getVersion()).isEqualTo(1);
        assertThat(saved.getEvidenceSource()).contains("最强技能组合").contains("Java + Python");
    }

    @Test
    @DisplayName("AC-45 课程联动优化洞察生成知识技能点建议")
    void ac45_courseInsightGeneratesSuggestion() {
        SuggestionItemVO item = service.toSuggestion("COURSE-大数据");

        assertThat(item.type()).isEqualTo("知识技能点");
        assertThat(item.priority()).isEqualTo("中");
        assertThat(item.dataTags()).containsExactly("大数据");
        assertThat(item.source()).contains("课程联动优化").contains("大数据");
        org.mockito.Mockito.verifyNoInteractions(skillTagMapper);
    }

    @Test
    @DisplayName("AC-45 弱关联提示洞察生成知识技能点建议")
    void ac45_weakInsightGeneratesSuggestion() {
        when(skillTagMapper.findById(3L)).thenReturn(tag(3L, "COBOL"));

        SuggestionItemVO item = service.toSuggestion("WEAK-3");

        assertThat(item.type()).isEqualTo("知识技能点");
        assertThat(item.priority()).isEqualTo("低");
        assertThat(item.description()).contains("COBOL");
        assertThat(item.dataTags()).containsExactly("COBOL");
    }

    @Test
    @DisplayName("AC-45 无数据洞察显式 400 且不生成建议")
    void ac45_noDataInsightRejected() {
        assertThatThrownBy(() -> service.toSuggestion("PAIR-NONE"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.toSuggestion("COURSE-UNAVAILABLE"))
                .isInstanceOf(ApiException.class);
        verify(suggestionMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-45 无法解析的洞察编号显式 400")
    void ac45_unknownInsightIdRejected() {
        assertThatThrownBy(() -> service.toSuggestion("FOO-1"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.toSuggestion("PAIR-1"))
                .isInstanceOf(ApiException.class);
        verify(suggestionMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-45 洞察涉及的技能标签不存在显式 400")
    void ac45_missingTagRejected() {
        when(skillTagMapper.findById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.toSuggestion("WEAK-9"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(suggestionMapper, never()).insert(any());
    }

    private static SkillTagEntity tag(Long id, String name) {
        SkillTagEntity entity = new SkillTagEntity();
        entity.setId(id);
        entity.setTagName(name);
        return entity;
    }
}
