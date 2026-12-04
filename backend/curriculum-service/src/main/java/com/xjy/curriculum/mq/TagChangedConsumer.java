package com.xjy.curriculum.mq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.curriculum.client.IndustryTagClient;
import com.xjy.curriculum.mapper.TagSyncMapper;
import com.xjy.curriculum.model.TagSyncEntity;
import com.xjy.curriculum.model.TagSyncSource;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.mq.ReliableConsumer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * tag-changed 事件消费者：标准技能标签变更后更新课程侧同步副本与技能点标签链。
 * 合并：链统一重指向保留标签（忽略重复）后删除被合并副本；修改：刷新副本名称/类型。
 * 业务键幂等 + 重试 + 死信，重复投递不重复生效（UH-18、ASM-03）。
 * 仅在配置 rocketmq.name-server 时装配（与发送端一致）。
 * Implements: spec.md#REQ-53、ASM-03；plan.md#4.4 ④；db-design.md#TABLE-35、LR-03。
 */
@Service
@ConditionalOnProperty(name = "rocketmq.name-server")
public class TagChangedConsumer {

    public static final String KIND_STD = "STD";
    static final String CHANGE_TYPE_MERGE = "合并";
    static final String CHANGE_TYPE_MODIFY = "修改";
    private static final int MAX_ATTEMPTS = 3;

    private final ObjectMapper objectMapper;
    private final TagSyncMapper tagSyncMapper;
    private final IndustryTagClient industryTagClient;
    private final ReliableConsumer reliableConsumer;
    private final Clock clock;

    public TagChangedConsumer(ObjectMapper objectMapper, TagSyncMapper tagSyncMapper,
                              IndustryTagClient industryTagClient, IdempotentGuard idempotentGuard,
                              MessagePublisher messagePublisher, Clock clock) {
        this.objectMapper = objectMapper;
        this.tagSyncMapper = tagSyncMapper;
        this.industryTagClient = industryTagClient;
        this.reliableConsumer =
                new ReliableConsumer(idempotentGuard, messagePublisher, MAX_ATTEMPTS);
        this.clock = clock;
    }

    /** MQ 入口：按事件业务键幂等消费。 */
    public void consume(String payload) {
        TagChangedEvent event = parse(payload);
        reliableConsumer.consume(MqTopic.TAG_CHANGED, businessKey(event), payload,
                ignored -> handle(event));
    }

    private void handle(TagChangedEvent event) {
        if (CHANGE_TYPE_MERGE.equals(event.changeType())) {
            handleMerge(event);
            return;
        }
        if (CHANGE_TYPE_MODIFY.equals(event.changeType())) {
            handleModify(event);
            return;
        }
        throw new IllegalArgumentException("未知标签变更类型：" + event.changeType());
    }

    /** 合并：链重指向保留标签，删除被合并副本。 */
    private void handleMerge(TagChangedEvent event) {
        String keepRef = String.valueOf(event.keepTagId());
        List<String> refs = new ArrayList<>();
        refs.add(keepRef);
        if (event.mergedTagIds() != null) {
            event.mergedTagIds().forEach(id -> refs.add(String.valueOf(id)));
        }
        List<TagSyncEntity> copies = tagSyncMapper.listByKindAndRefs(KIND_STD, refs);
        List<TagSyncEntity> mergedCopies = copies.stream()
                .filter(copy -> !keepRef.equals(copy.getSourceTagRef())).toList();
        if (mergedCopies.isEmpty()) {
            return;
        }
        TagSyncEntity keepCopy = copies.stream()
                .filter(copy -> keepRef.equals(copy.getSourceTagRef())).findFirst().orElse(null);
        if (keepCopy == null) {
            throw new IllegalStateException("tag-changed 合并事件缺少保留标签副本：keepTagId="
                    + event.keepTagId() + "，被合并=" + event.mergedTagIds());
        }
        List<Long> mergedCopyIds = mergedCopies.stream().map(TagSyncEntity::getId).toList();
        for (TagSyncMapper.TagLink link : tagSyncMapper.listLinksByTagSyncIds(mergedCopyIds)) {
            tagSyncMapper.insertLinkIgnore(link.skillPointId(), keepCopy.getId());
            tagSyncMapper.deleteLink(link.skillPointId(), link.tagSyncId());
        }
        tagSyncMapper.deleteByIds(mergedCopyIds);
    }

    /** 修改：从同步源刷新标准标签副本名称/类型。 */
    private void handleModify(TagChangedEvent event) {
        String ref = String.valueOf(event.keepTagId());
        TagSyncEntity copy = tagSyncMapper.findByKindAndRef(KIND_STD, ref);
        if (copy == null) {
            return;
        }
        TagSyncSource source = industryTagClient.fetch();
        if (source == null || source.stdTags() == null) {
            throw new IllegalStateException("标签同步源不可用：data-service 未返回标准标签清单");
        }
        TagSyncSource.StdTag stdTag = source.stdTags().stream()
                .filter(tag -> tag.id() == event.keepTagId()).findFirst().orElse(null);
        if (stdTag == null) {
            throw new IllegalStateException("标签同步源缺少标准标签：id=" + event.keepTagId());
        }
        copy.setTagCode(stdTag.tagCode());
        copy.setTagName(stdTag.tagName());
        copy.setTagType(stdTag.tagType());
        copy.setSyncedAt(LocalDateTime.now(clock));
        tagSyncMapper.update(copy);
    }

    private TagChangedEvent parse(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("tag-changed 事件消息为空");
        }
        try {
            TagChangedEvent event = objectMapper.readValue(payload, TagChangedEvent.class);
            if (event.changeType() == null || event.changeType().isBlank()) {
                throw new IllegalArgumentException("tag-changed 事件缺少变更类型");
            }
            return event;
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("tag-changed 事件解析失败：" + ex.getOriginalMessage(), ex);
        }
    }

    /** 与生产端一致：合并=保留标签+排序后被合并标签；修改=标签+消息体哈希。 */
    private static String businessKey(TagChangedEvent event) {
        if (CHANGE_TYPE_MERGE.equals(event.changeType())) {
            String merged = event.mergedTagIds() == null ? "" : event.mergedTagIds().stream()
                    .sorted().map(String::valueOf).collect(Collectors.joining("_"));
            return "MERGE-" + event.keepTagId() + "-" + merged;
        }
        return "MODIFY-" + event.keepTagId() + "-" + event.hashCode();
    }

    /** tag-changed 事件契约（与 data-service TagChangedPublisher 一致）。 */
    public record TagChangedEvent(String changeType, long keepTagId, List<Long> mergedTagIds) {
    }
}
