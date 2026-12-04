package com.xjy.curriculum.service;

import com.xjy.curriculum.client.IndustryTagClient;
import com.xjy.curriculum.mapper.TagSyncMapper;
import com.xjy.curriculum.model.TagSyncEntity;
import com.xjy.curriculum.model.TagSyncResultVO;
import com.xjy.curriculum.model.TagSyncSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T196：标签同步测试（AC-53）。
 * "同步产业技能标签"将岗位侧技能要求标签写入课程侧副本；重复同步更新不新增；源不可用显式失败。
 * Implements: spec.md#REQ-53、AC-53；plan.md#3.2 `/course-updates/tag-sync`。
 */
@DisplayName("IndustryTagSyncService 标签同步（AC-53）")
class IndustryTagSyncServiceTest {

    private TagSyncMapper tagSyncMapper;
    private IndustryTagClient industryTagClient;
    private IndustryTagSyncService service;

    @BeforeEach
    void setUp() {
        tagSyncMapper = mock(TagSyncMapper.class);
        industryTagClient = mock(IndustryTagClient.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T02:00:00Z"),
                ZoneId.of("Asia/Shanghai"));
        service = new IndustryTagSyncService(tagSyncMapper, industryTagClient, clock);
    }

    @Test
    @DisplayName("AC-53 同步产业技能标签：新增缺失副本、更新已有副本")
    void ac53_syncUpsertsIndustryCopies() {
        when(industryTagClient.fetch()).thenReturn(new TagSyncSource(
                List.of(new TagSyncSource.IndustryTag("Java", "Java", "技能"),
                        new TagSyncSource.IndustryTag("Spring", "Spring", "工具")),
                List.of()));
        TagSyncEntity existing = copy(5L, "Java");
        when(tagSyncMapper.findByKindAndRef("INDUSTRY", "Java")).thenReturn(existing);
        when(tagSyncMapper.findByKindAndRef("INDUSTRY", "Spring")).thenReturn(null);

        TagSyncResultVO result = service.sync();

        assertThat(result.synced()).isEqualTo(2);
        assertThat(result.total()).isEqualTo(2);
        ArgumentCaptor<TagSyncEntity> inserted = ArgumentCaptor.forClass(TagSyncEntity.class);
        verify(tagSyncMapper).insert(inserted.capture());
        assertThat(inserted.getValue().getTagKind()).isEqualTo("INDUSTRY");
        assertThat(inserted.getValue().getSourceTagRef()).isEqualTo("Spring");
        assertThat(inserted.getValue().getTagName()).isEqualTo("Spring");
        assertThat(inserted.getValue().getTagType()).isEqualTo("工具");
        assertThat(inserted.getValue().getTagCode()).isNull();
        verify(tagSyncMapper).update(existing);
        assertThat(existing.getTagName()).isEqualTo("Java");
        assertThat(existing.getSyncedAt()).isNotNull();
    }

    @Test
    @DisplayName("AC-53 重复同步同一标签：按业务键更新，不重复插入")
    void ac53_repeatedSyncUpdatesWithoutDuplicates() {
        when(industryTagClient.fetch()).thenReturn(new TagSyncSource(
                List.of(new TagSyncSource.IndustryTag("Java", "Java", "技能"),
                        new TagSyncSource.IndustryTag("Java", "Java", "技能")),
                List.of()));
        when(tagSyncMapper.findByKindAndRef("INDUSTRY", "Java")).thenReturn(copy(5L, "Java"));

        TagSyncResultVO result = service.sync();

        assertThat(result.synced()).isEqualTo(1);
        assertThat(result.total()).isEqualTo(2);
        verify(tagSyncMapper, never()).insert(any());
        verify(tagSyncMapper).update(any(TagSyncEntity.class));
    }

    @Test
    @DisplayName("REQ-07 标准技能标签同步：写入 tag_sync(STD)，source_ref=std_skill_tag.id")
    void req07_syncUpsertsStdCopies() {
        when(industryTagClient.fetch()).thenReturn(new TagSyncSource(
                List.of(),
                List.of(new TagSyncSource.StdTag(35L, "STD-GIT", "Git", "工具"))));
        when(tagSyncMapper.findByKindAndRef("STD", "35")).thenReturn(null);

        TagSyncResultVO result = service.sync();

        assertThat(result.synced()).isEqualTo(1);
        assertThat(result.total()).isEqualTo(1);
        ArgumentCaptor<TagSyncEntity> inserted = ArgumentCaptor.forClass(TagSyncEntity.class);
        verify(tagSyncMapper).insert(inserted.capture());
        assertThat(inserted.getValue().getTagKind()).isEqualTo("STD");
        assertThat(inserted.getValue().getSourceTagRef()).isEqualTo("35");
        assertThat(inserted.getValue().getTagCode()).isEqualTo("STD-GIT");
        assertThat(inserted.getValue().getTagName()).isEqualTo("Git");
    }

    @Test
    @DisplayName("REQ-07 标准技能标签缺少有效 ID：显式失败")
    void req07_invalidStdTagFailsExplicitly() {
        when(industryTagClient.fetch()).thenReturn(new TagSyncSource(
                List.of(),
                List.of(new TagSyncSource.StdTag(0L, "STD-X", "无效标签", "技能"))));

        assertThatThrownBy(() -> service.sync())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("缺少有效 ID");
        verify(tagSyncMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-53 同步源不可用：显式失败且不写入副本")
    void ac53_sourceUnavailableFailsExplicitly() {
        when(industryTagClient.fetch()).thenReturn(null);

        assertThatThrownBy(() -> service.sync())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("同步源不可用");
        verify(tagSyncMapper, never()).insert(any());
        verify(tagSyncMapper, never()).update(any());
    }

    @Test
    @DisplayName("AC-53 同步源标签缺失名称：显式失败")
    void ac53_invalidSourceTagFailsExplicitly() {
        when(industryTagClient.fetch()).thenReturn(new TagSyncSource(
                List.of(new TagSyncSource.IndustryTag("Java", " ", "技能")), List.of()));

        assertThatThrownBy(() -> service.sync())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("缺少标签名称");
        verify(tagSyncMapper, never()).insert(any());
        verify(tagSyncMapper, never()).findByKindAndRef(anyString(), eq("Java"));
    }

    @Test
    @DisplayName("AC-53 标签候选集：默认 INDUSTRY，非法类型显式 400")
    void ac53_listOptionsDefaultsToIndustry() {
        when(tagSyncMapper.listByKind("INDUSTRY")).thenReturn(List.of(copy(11L, "Java")));

        var options = service.listOptions(null);

        assertThat(options).hasSize(1);
        assertThat(options.get(0).id()).isEqualTo(11L);
        assertThat(options.get(0).tagName()).isEqualTo("Java");

        assertThatThrownBy(() -> service.listOptions("OTHER"))
                .isInstanceOf(com.xjy.web.ApiException.class);
    }

    private static TagSyncEntity copy(long id, String ref) {
        TagSyncEntity entity = new TagSyncEntity();
        entity.setId(id);
        entity.setTagKind("INDUSTRY");
        entity.setSourceTagRef(ref);
        entity.setTagName(ref);
        entity.setTagType("技能");
        return entity;
    }
}
