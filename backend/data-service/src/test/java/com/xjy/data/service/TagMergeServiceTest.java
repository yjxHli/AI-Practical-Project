package com.xjy.data.service;

import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.mapper.TagMergeMapper;
import com.xjy.data.model.MergeResultVO;
import com.xjy.data.model.SkillTagEntity;
import com.xjy.data.model.TagMergeCommand;
import com.xjy.data.mq.TagChangedPublisher;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * T127：标签合并测试（映射重指向保留标签、记录版本、发布 tag-changed 事件、不可自合并）。
 * Implements: spec.md#REQ-07、AC-67、ASM-03；plan.md#3.2 /api/v1/skill-tags/merge；
 * db-design.md#TABLE-21、TABLE-22、REL-09。
 */
class TagMergeServiceTest {

    private final SkillTagMapper skillTagMapper = mock(SkillTagMapper.class);
    private final TagMergeMapper tagMergeMapper = mock(TagMergeMapper.class);
    private final TagChangedPublisher tagChangedPublisher = mock(TagChangedPublisher.class);
    private final com.xjy.data.stats.DashboardCache dashboardCache =
            mock(com.xjy.data.stats.DashboardCache.class);
    private TagMergeService service;

    @BeforeEach
    void setUp() {
        service = new TagMergeService(skillTagMapper, tagMergeMapper, tagChangedPublisher,
                dashboardCache);
    }

    @Test
    @DisplayName("AC-67 合并标签：映射统一指向保留标签、记录版本、发布 tag-changed 事件、返回受影响映射数")
    void ac67_mergeTags_redirectsMappingsRecordsVersionAndPublishesEvent() {
        when(skillTagMapper.findById(1L)).thenReturn(tag(1L, "SK-001", "Java"));
        when(skillTagMapper.findById(2L)).thenReturn(tag(2L, "SK-002", "JAVA"));
        when(skillTagMapper.findById(3L)).thenReturn(tag(3L, "SK-003", "Java语言"));
        when(tagMergeMapper.redirectMappings(List.of(2L, 3L), 1L)).thenReturn(7);

        MergeResultVO result = service.merge(new TagMergeCommand(1L, List.of(2L, 3L)), "42");

        assertThat(result.keepTagId()).isEqualTo(1L);
        assertThat(result.mergedTagIds()).containsExactly(2L, 3L);
        assertThat(result.affectedMappingCount()).isEqualTo(7);
        verify(tagMergeMapper).redirectMappings(List.of(2L, 3L), 1L);
        verify(tagMergeMapper).disableTags(List.of(2L, 3L));
        verify(tagMergeMapper).insertMergeLog("合并", 1L, 2L, 1L, "42");
        verify(tagMergeMapper).insertMergeLog("合并", 1L, 3L, 1L, "42");
        verify(tagChangedPublisher).publishMerge(1L, List.of(2L, 3L));
    }

    @Test
    @DisplayName("AC-67 合并选项非法（空列表/含保留标签/重复标签）：显式 400，不产生任何变更")
    void ac67_invalidMergeSelection_rejected() {
        assertThatThrownBy(() -> service.merge(new TagMergeCommand(1L, List.of()), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.merge(new TagMergeCommand(1L, List.of(1L, 2L)), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.merge(new TagMergeCommand(1L, List.of(2L, 2L)), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.merge(new TagMergeCommand(null, List.of(2L)), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.merge(new TagMergeCommand(1L, null), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));

        verifyNoInteractions(tagMergeMapper, tagChangedPublisher);
    }

    @Test
    @DisplayName("AC-67 保留标签不存在：显式 404，不重指向不记版本不发事件")
    void ac67_missingKeepTag_notFound() {
        when(skillTagMapper.findById(1L)).thenReturn(null);

        assertThatThrownBy(() -> service.merge(new TagMergeCommand(1L, List.of(2L)), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        verify(tagMergeMapper, never()).redirectMappings(anyList(), anyLong());
        verifyNoInteractions(tagChangedPublisher);
    }

    @Test
    @DisplayName("AC-67 被合并标签不存在：显式 404，不做部分合并")
    void ac67_missingMergedTag_notFound() {
        when(skillTagMapper.findById(1L)).thenReturn(tag(1L, "SK-001", "Java"));
        when(skillTagMapper.findById(2L)).thenReturn(tag(2L, "SK-002", "JAVA"));
        when(skillTagMapper.findById(3L)).thenReturn(null);

        assertThatThrownBy(() -> service.merge(new TagMergeCommand(1L, List.of(2L, 3L)), "42"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        verify(tagMergeMapper, never()).redirectMappings(anyList(), anyLong());
        verifyNoInteractions(tagChangedPublisher);
    }

    @Test
    @DisplayName("AC-67 缺少操作人：显式 400（合并需留痕，操作人不可缺省）")
    void ac67_missingOperator_rejected() {
        assertThatThrownBy(() -> service.merge(new TagMergeCommand(1L, List.of(2L)), " "))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));

        verifyNoInteractions(tagMergeMapper, tagChangedPublisher);
        verify(skillTagMapper, never()).findById(anyLong());
        verify(skillTagMapper, never()).findIdByCode(anyString());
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
