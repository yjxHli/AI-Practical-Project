package com.xjy.mq;

/**
 * MQ Topic 白名单（§4.4 清单外零新增）。
 * 5 类用途对应 7 个物理 Topic：打标任务/回执、建议任务/回执、审计、标签变更、死信。
 * Implements: plan.md#4.4 中间件使用清单；plan.md#1.4 AD-04。
 */
public enum MqTopic {

    AI_TAGGING_TASK("ai-tagging-task"),
    AI_TAGGING_RESULT("ai-tagging-result"),
    SUGGESTION_TASK("suggestion-task"),
    SUGGESTION_RESULT("suggestion-result"),
    AUDIT_LOG("audit-log"),
    TAG_CHANGED("tag-changed"),
    DEAD_LETTER("dead-letter");

    private final String topicName;

    MqTopic(String topicName) {
        this.topicName = topicName;
    }

    public String topicName() {
        return topicName;
    }
}
