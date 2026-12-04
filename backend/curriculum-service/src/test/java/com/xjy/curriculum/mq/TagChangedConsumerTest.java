package com.xjy.curriculum.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.curriculum.client.IndustryTagClient;
import com.xjy.curriculum.mapper.TagSyncMapper;
import com.xjy.curriculum.model.TagSyncEntity;
import com.xjy.curriculum.model.TagSyncSource;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T196：tag-changed 消费测试（AC-53/ASM-03）。
 * 合并后技能点标签链统一指向保留标签并删除被合并副本；修改刷新副本；消费幂等（UH-18）。
 * Implements: spec.md#REQ-53、ASM-03；plan.md#4.4 ④；db-design.md#TABLE-35、LR-03。
 */
@DisplayName("TagChangedConsumer 标签变更消费（AC-53/ASM-03）")
class TagChangedConsumerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final IdempotentGuard idempotentGuard = mock(IdempotentGuard.class);
    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);
    private final TagSyncMapper tagSyncMapper = mock(TagSyncMapper.class);
    private final IndustryTagClient industryTagClient = mock(IndustryTagClient.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T02:00:00Z"),
            ZoneId.of("Asia/Shanghai"));
    private TagChangedConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new TagChangedConsumer(objectMapper, tagSyncMapper, industryTagClient,
                idempotentGuard, messagePublisher, clock);
        when(idempotentGuard.tryMarkProcessed(anyString())).thenReturn(true);
    }

    @Test
    @DisplayName("AC-53 合并事件：技能点链重指向保留标签并删除被合并副本")
    void ac53_mergeRepointsLinksToKeepTag() {
        when(tagSyncMapper.listByKindAndRefs("STD", List.of("1", "2")))
                .thenReturn(List.of(copy(10L, "1"), copy(11L, "2")));
        when(tagSyncMapper.listLinksByTagSyncIds(List.of(11L)))
                .thenReturn(List.of(new TagSyncMapper.TagLink(100L, 11L),
                        new TagSyncMapper.TagLink(101L, 11L)));

        consumer.consume("{\"changeType\":\"合并\",\"keepTagId\":1,\"mergedTagIds\":[2]}");

        verify(tagSyncMapper).insertLinkIgnore(100L, 10L);
        verify(tagSyncMapper).insertLinkIgnore(101L, 10L);
        verify(tagSyncMapper).deleteLink(100L, 11L);
        verify(tagSyncMapper).deleteLink(101L, 11L);
        verify(tagSyncMapper).deleteByIds(List.of(11L));
        verify(messagePublisher, never()).publish(eq(MqTopic.DEAD_LETTER), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-53 课程侧无被合并副本：合并事件无操作")
    void ac53_mergeWithoutCopiesIsNoop() {
        when(tagSyncMapper.listByKindAndRefs("STD", List.of("1", "2")))
                .thenReturn(List.of(copy(10L, "1")));

        consumer.consume("{\"changeType\":\"合并\",\"keepTagId\":1,\"mergedTagIds\":[2]}");

        verify(tagSyncMapper, never()).listLinksByTagSyncIds(anyList());
        verify(tagSyncMapper, never()).deleteByIds(anyList());
    }

    @Test
    @DisplayName("AC-53 合并缺少保留标签副本：显式失败并转死信")
    void ac53_mergeWithoutKeepCopyFailsExplicitly() {
        when(tagSyncMapper.listByKindAndRefs("STD", List.of("1", "2")))
                .thenReturn(List.of(copy(11L, "2")));

        assertThatThrownBy(() -> consumer.consume(
                "{\"changeType\":\"合并\",\"keepTagId\":1,\"mergedTagIds\":[2]}"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("缺少保留标签副本");
        verify(messagePublisher).publish(eq(MqTopic.DEAD_LETTER), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-53 修改事件：刷新标准标签副本名称与类型")
    void ac53_modifyRefreshesCopy() {
        TagSyncEntity copy = copy(10L, "5");
        copy.setTagCode("T05");
        copy.setTagName("旧名称");
        when(tagSyncMapper.findByKindAndRef("STD", "5")).thenReturn(copy);
        when(industryTagClient.fetch()).thenReturn(new TagSyncSource(List.of(),
                List.of(new TagSyncSource.StdTag(5L, "T05", "Java", "技能"))));

        consumer.consume("{\"changeType\":\"修改\",\"keepTagId\":5,\"mergedTagIds\":[]}");

        ArgumentCaptor<TagSyncEntity> updated = ArgumentCaptor.forClass(TagSyncEntity.class);
        verify(tagSyncMapper).update(updated.capture());
        assertThat(updated.getValue().getTagName()).isEqualTo("Java");
        assertThat(updated.getValue().getTagCode()).isEqualTo("T05");
        assertThat(updated.getValue().getSyncedAt()).isNotNull();
    }

    @Test
    @DisplayName("AC-53 修改事件但课程侧无副本：不访问同步源")
    void ac53_modifyWithoutCopyIsNoop() {
        when(tagSyncMapper.findByKindAndRef("STD", "5")).thenReturn(null);

        consumer.consume("{\"changeType\":\"修改\",\"keepTagId\":5,\"mergedTagIds\":[]}");

        verify(industryTagClient, never()).fetch();
        verify(tagSyncMapper, never()).update(any());
    }

    @Test
    @DisplayName("UH-18 重复投递：幂等键命中后不重复执行")
    void uh18_duplicateDeliveryIsIdempotent() {
        when(idempotentGuard.tryMarkProcessed(anyString())).thenReturn(false);

        consumer.consume("{\"changeType\":\"合并\",\"keepTagId\":1,\"mergedTagIds\":[2]}");

        verify(tagSyncMapper, never()).listByKindAndRefs(anyString(), anyList());
        verify(messagePublisher, never()).publish(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-53 未知变更类型：显式失败并重试转死信")
    void ac53_unknownChangeTypeFailsExplicitly() {
        assertThatThrownBy(() -> consumer.consume(
                "{\"changeType\":\"新增\",\"keepTagId\":1,\"mergedTagIds\":[]}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("未知标签变更类型");
        verify(messagePublisher, times(1))
                .publish(eq(MqTopic.DEAD_LETTER), anyString(), anyString());
    }

    private static TagSyncEntity copy(long id, String ref) {
        TagSyncEntity entity = new TagSyncEntity();
        entity.setId(id);
        entity.setTagKind("STD");
        entity.setSourceTagRef(ref);
        entity.setTagName(ref);
        entity.setTagType("技能");
        return entity;
    }
}
