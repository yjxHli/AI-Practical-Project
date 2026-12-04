package com.xjy.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.mapper.TagOverviewMapper;
import com.xjy.data.model.SkillTagEntity;
import com.xjy.data.model.TagOverviewVO;
import com.xjy.data.model.TagVersionVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 标签体系概览统计口径与版本记录解析测试（概览与列表口径一致：全部标准标签）。
 * Implements: spec.md#REQ-07；plan.md#3.2 /api/v1/skill-tags/overview、/{id}/versions。
 */
class TagOverviewServiceTest {

    private final TagOverviewMapper tagOverviewMapper = mock(TagOverviewMapper.class);
    private final SkillTagMapper skillTagMapper = mock(SkillTagMapper.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private TagOverviewService service;

    @BeforeEach
    void setUp() {
        service = new TagOverviewService(tagOverviewMapper, skillTagMapper, objectMapper);
    }

    @Test
    @DisplayName("REQ-07 概览：占比=分类项数÷全部标签项数×100，保留 1 位小数")
    void req07_overview_computesRatios() {
        when(tagOverviewMapper.countByCategory()).thenReturn(List.of(
                new TagOverviewMapper.CategoryCountRow("AI", 1L),
                new TagOverviewMapper.CategoryCountRow("后端", 2L)));

        TagOverviewVO overview = service.overview();

        assertThat(overview.totalTags()).isEqualTo(3L);
        assertThat(overview.categories()).hasSize(2);
        assertThat(overview.categories().get(0).category()).isEqualTo("AI");
        assertThat(overview.categories().get(0).ratio()).isEqualTo(33.3);
        assertThat(overview.categories().get(1).ratio()).isEqualTo(66.7);
    }

    @Test
    @DisplayName("REQ-07 概览：无标签时总数为 0、占比不出现除零")
    void req07_overview_empty() {
        when(tagOverviewMapper.countByCategory()).thenReturn(List.of());

        TagOverviewVO overview = service.overview();

        assertThat(overview.totalTags()).isZero();
        assertThat(overview.categories()).isEmpty();
    }

    @Test
    @DisplayName("REQ-07 版本记录：变更类型/合并指向/操作人/时间/变更内容按倒序返回")
    void req07_versions_mapsRows() {
        when(skillTagMapper.findById(1L)).thenReturn(tag(1L, "SK-001", "Java"));
        when(tagOverviewMapper.findVersions(1L)).thenReturn(List.of(
                new TagOverviewMapper.VersionRow(21L, "合并", 2L, 1L, null, "42",
                        LocalDateTime.of(2026, 11, 27, 10, 30)),
                new TagOverviewMapper.VersionRow(20L, "修改", null, null,
                        "{\"jobTagId\":7,\"standardTagId\":1}", "42",
                        LocalDateTime.of(2026, 11, 26, 9, 0))));

        List<TagVersionVO> versions = service.versions(1L);

        assertThat(versions).hasSize(2);
        assertThat(versions.get(0).changeType()).isEqualTo("合并");
        assertThat(versions.get(0).mergedFromTagId()).isEqualTo(2L);
        assertThat(versions.get(0).mergedToTagId()).isEqualTo(1L);
        assertThat(versions.get(0).createdAt()).isEqualTo("2026-11-27 10:30:00");
        assertThat(versions.get(0).payload().isNull()).isTrue();
        assertThat(versions.get(1).changeType()).isEqualTo("修改");
        JsonNode payload = versions.get(1).payload();
        assertThat(payload.get("jobTagId").asLong()).isEqualTo(7L);
        assertThat(payload.get("standardTagId").asLong()).isEqualTo(1L);
    }

    @Test
    @DisplayName("REQ-07 版本记录：标签不存在显式 404")
    void req07_versions_missingTagNotFound() {
        when(skillTagMapper.findById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.versions(99L))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    private static SkillTagEntity tag(Long id, String code, String name) {
        SkillTagEntity entity = new SkillTagEntity();
        entity.setId(id);
        entity.setTagCode(code);
        entity.setTagName(name);
        entity.setTagType("技能");
        entity.setCategory("后端");
        entity.setStatus("ACTIVE");
        return entity;
    }
}
