package com.xjy.data.mq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.service.SuggestionResultService;
import com.xjy.data.service.SuggestionResultService.SuggestionResultItem;
import com.xjy.data.service.SuggestionTaskStore;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.mq.ReliableConsumer;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 建议结果消费：消费 suggestion-result，落库建议并驱动生成任务进度 待处理 → 已完成/失败。
 * 落库失败显式更新失败进度并抛出（重试/死信），不静默成功（INV-07）。
 * 消费按任务编码幂等（UH-18），整批事务写入由 SuggestionResultService 保证。
 * Implements: spec.md#REQ-19、REQ-20、AC-24、AC-25、INV-05；plan.md#4.4 suggestion-result。
 */
@Service
public class SuggestionResultConsumer {

    private static final int MAX_ATTEMPTS = 3;
    private static final String RESULT_COMPLETED = "COMPLETED";
    private static final String RESULT_FAILED = "FAILED";
    private static final String DEFAULT_FAILURE_MESSAGE = "建议生成失败";

    private final ObjectMapper objectMapper;
    private final SuggestionResultService suggestionResultService;
    private final SuggestionTaskStore taskStore;
    private final ReliableConsumer reliableConsumer;

    public SuggestionResultConsumer(ObjectMapper objectMapper,
                                    SuggestionResultService suggestionResultService,
                                    SuggestionTaskStore taskStore, IdempotentGuard idempotentGuard,
                                    MessagePublisher messagePublisher) {
        this.objectMapper = objectMapper;
        this.suggestionResultService = suggestionResultService;
        this.taskStore = taskStore;
        this.reliableConsumer =
                new ReliableConsumer(idempotentGuard, messagePublisher, MAX_ATTEMPTS);
    }

    /** MQ 入口：解析结果消息并按任务编码幂等消费。 */
    public void consume(String payload) {
        SuggestionResultMessage message = parse(payload);
        reliableConsumer.consume(MqTopic.SUGGESTION_RESULT, message.businessKey(), payload,
                ignored -> handle(message));
    }

    private void handle(SuggestionResultMessage message) {
        if (RESULT_COMPLETED.equals(message.status())) {
            applyCompleted(message);
            return;
        }
        if (RESULT_FAILED.equals(message.status())) {
            taskStore.update(message.taskId(), SuggestionTaskStore.STATUS_FAILED, 0,
                    hasText(message.errorMessage()) ? message.errorMessage()
                            : DEFAULT_FAILURE_MESSAGE);
            return;
        }
        throw new IllegalArgumentException("建议结果状态非法：" + message.status());
    }

    private void applyCompleted(SuggestionResultMessage message) {
        try {
            int count = suggestionResultService.persist(message.suggestions());
            taskStore.update(message.taskId(), SuggestionTaskStore.STATUS_COMPLETED, 100,
                    "建议生成完成，共 " + count + " 条");
        } catch (RuntimeException ex) {
            taskStore.update(message.taskId(), SuggestionTaskStore.STATUS_FAILED, 0,
                    DEFAULT_FAILURE_MESSAGE + "：" + ex.getMessage());
            throw ex;
        }
    }

    private SuggestionResultMessage parse(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("建议结果消息为空");
        }
        try {
            SuggestionResultMessage message =
                    objectMapper.readValue(payload, SuggestionResultMessage.class);
            if (!hasText(message.taskId())) {
                throw new IllegalArgumentException("建议结果消息缺少任务编码");
            }
            return message;
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("建议结果消息解析失败：" + ex.getOriginalMessage(), ex);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** 建议结果消息（与 ai-service SuggestionResultMessage 契约一致）。 */
    public record SuggestionResultMessage(String taskId, String status,
                                          List<SuggestionResultItem> suggestions,
                                          String errorMessage) {

        public String businessKey() {
            if (!hasText(taskId)) {
                throw new IllegalArgumentException("建议结果缺少任务编码");
            }
            return taskId;
        }
    }
}
