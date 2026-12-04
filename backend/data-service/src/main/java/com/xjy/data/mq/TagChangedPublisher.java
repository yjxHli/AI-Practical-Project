package com.xjy.data.mq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;
import java.util.stream.Collectors;

/**
 * tag-changed 事件发布器：标准技能标签合并/修改后通知 curriculum-service 同步 tag_sync 副本。
 * 事件契约：changeType（合并/修改）、keepTagId（保留/变更标签）、mergedTagIds（被合并标签，修改时为空）。
 * 合并使用确定性业务键，重复发布由消费端幂等去重（REQ-53、ASM-03、LR-03）。
 * Implements: spec.md#REQ-53、ASM-03；plan.md#4.4 ④；db-design.md#LR-03、TABLE-22。
 */
@Component
public class TagChangedPublisher {

    public static final String CHANGE_TYPE_MERGE = "合并";
    public static final String CHANGE_TYPE_MODIFY = "修改";

    private final MessagePublisher messagePublisher;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TagChangedPublisher(MessagePublisher messagePublisher, ObjectMapper objectMapper,
                               Clock clock) {
        this.messagePublisher = messagePublisher;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public void publishMerge(long keepTagId, List<Long> mergedTagIds) {
        List<Long> merged = mergedTagIds.stream().sorted().toList();
        String businessKey = "MERGE-" + keepTagId + "-" + merged.stream()
                .map(String::valueOf).collect(Collectors.joining("_"));
        publish(new TagChangedEvent(CHANGE_TYPE_MERGE, keepTagId, merged), businessKey);
    }

    public void publishModified(long tagId) {
        publish(new TagChangedEvent(CHANGE_TYPE_MODIFY, tagId, List.of()),
                "MODIFY-" + tagId + "-" + clock.millis());
    }

    private void publish(TagChangedEvent event, String businessKey) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("tag-changed 事件序列化失败，businessKey=" + businessKey, ex);
        }
        messagePublisher.publish(MqTopic.TAG_CHANGED, businessKey, payload);
    }

    public record TagChangedEvent(String changeType, long keepTagId, List<Long> mergedTagIds) {
    }
}
