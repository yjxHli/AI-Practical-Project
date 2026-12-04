package com.xjy.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.mapper.TagMappingMapper;
import com.xjy.data.model.SkillTagEntity;
import com.xjy.data.model.TagMappingCommand;
import com.xjy.data.model.UnmappedTagVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T131：标签映射与校正测试（原始/抽取标签只增保留、未映射显式标记、校正结果为准并留痕）。
 * Implements: spec.md#REQ-08、AC-09、AC-10、INV-03；
 * plan.md#3.2 /api/v1/skill-tags/unmapped、/api/v1/skill-tags/mappings/correct；
 * db-design.md#TABLE-19、TABLE-21、TABLE-22、MapMethod、MapStatus。
 */
class TagMappingServiceTest {

    private final TagMappingMapper tagMappingMapper = mock(TagMappingMapper.class);
    private final SkillTagMapper skillTagMapper = mock(SkillTagMapper.class);
    private final com.xjy.data.stats.DashboardCache dashboardCache =
            mock(com.xjy.data.stats.DashboardCache.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private TagMappingService service;

    @BeforeEach
    void setUp() {
        service = new TagMappingService(tagMappingMapper, skillTagMapper, dashboardCache,
                objectMapper);
    }

    @Test
    @DisplayName("AC-09 未映射标签：原始（IMPORTED）与抽取（EXTRACTED）标签均保留，显式标记“未映射”")
    void ac09_unmappedTags_explicitlyMarkedAndSourcesRetained() {
        when(tagMappingMapper.findUnmapped()).thenReturn(List.of(
                new TagMappingMapper.UnmappedRow(7L, 70L, "LLM", "技能", "EXTRACTED"),
                new TagMappingMapper.UnmappedRow(8L, 80L, "K8s", "工具", "IMPORTED")));

        List<UnmappedTagVO> unmapped = service.listUnmapped();

        assertThat(unmapped).hasSize(2);
        assertThat(unmapped.get(0).jobTagId()).isEqualTo(7L);
        assertThat(unmapped.get(0).tagName()).isEqualTo("LLM");
        assertThat(unmapped.get(0).tagSource()).isEqualTo("EXTRACTED");
        assertThat(unmapped.get(0).mapStatus()).isEqualTo("UNMAPPED");
        assertThat(unmapped.get(1).tagName()).isEqualTo("K8s");
        assertThat(unmapped.get(1).tagSource()).isEqualTo("IMPORTED");
        assertThat(unmapped.get(1).mapStatus()).isEqualTo("UNMAPPED");
    }

    @Test
    @DisplayName("AC-10 标签校正：校正结果生效（MANUAL/MAPPED），并保留校正记录与操作人")
    void ac10_correctMapping_effectiveAndRecorded() throws Exception {
        when(tagMappingMapper.findMappingByJobTagId(7L)).thenReturn(
                new TagMappingMapper.MappingRow(7L, null, "UNMAPPED", "AI", "LLM"));
        when(skillTagMapper.findById(3L)).thenReturn(tag(3L, "SK-003", "大模型"));
        when(tagMappingMapper.correctMapping(7L, 3L, "42")).thenReturn(1);

        service.correct(new TagMappingCommand(7L, 3L), "42");

        verify(tagMappingMapper).correctMapping(7L, 3L, "42");
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(tagMappingMapper).insertCorrectionLog(eq(3L), payload.capture(), eq("42"));
        JsonNode record = objectMapper.readTree(payload.getValue());
        assertThat(record.get("jobTagId").asLong()).isEqualTo(7L);
        assertThat(record.get("tagName").asText()).isEqualTo("LLM");
        assertThat(record.get("previousMapStatus").asText()).isEqualTo("UNMAPPED");
        assertThat(record.hasNonNull("previousStdTagId")).isFalse();
        assertThat(record.get("standardTagId").asLong()).isEqualTo(3L);
    }

    @Test
    @DisplayName("AC-10 校正校验：映射不存在/标准标签不存在显式 404，参数缺失或操作人缺失显式 400")
    void ac10_correctMapping_rejectsInvalidInput() {
        when(tagMappingMapper.findMappingByJobTagId(7L)).thenReturn(null);
        when(tagMappingMapper.findMappingByJobTagId(8L)).thenReturn(
                new TagMappingMapper.MappingRow(8L, null, "UNMAPPED", "AI", "K8s"));
        when(skillTagMapper.findById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.correct(new TagMappingCommand(7L, 3L), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> service.correct(new TagMappingCommand(8L, 99L), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        assertThatThrownBy(() -> service.correct(new TagMappingCommand(null, 3L), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.correct(new TagMappingCommand(8L, null), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.correct(new TagMappingCommand(8L, 3L), " "))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));

        verify(tagMappingMapper, never()).correctMapping(anyLong(), anyLong(), anyString());
        verify(tagMappingMapper, never()).insertCorrectionLog(anyLong(), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-10 校正失败：更新未命中显式 409，不写校正记录")
    void ac10_correctMapping_updateMissed_conflict() {
        when(tagMappingMapper.findMappingByJobTagId(7L)).thenReturn(
                new TagMappingMapper.MappingRow(7L, null, "UNMAPPED", "AI", "LLM"));
        when(skillTagMapper.findById(3L)).thenReturn(tag(3L, "SK-003", "大模型"));
        when(tagMappingMapper.correctMapping(7L, 3L, "42")).thenReturn(0);

        assertThatThrownBy(() -> service.correct(new TagMappingCommand(7L, 3L), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        verify(tagMappingMapper, never()).insertCorrectionLog(anyLong(), anyString(), anyString());
    }

    private static SkillTagEntity tag(Long id, String code, String name) {
        SkillTagEntity entity = new SkillTagEntity();
        entity.setId(id);
        entity.setTagCode(code);
        entity.setTagName(name);
        entity.setTagType("技能");
        entity.setCategory("AI");
        entity.setStatus("ACTIVE");
        return entity;
    }
}
