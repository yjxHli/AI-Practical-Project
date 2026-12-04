package com.xjy.ai.mq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.client.SuggestionInputClient;
import com.xjy.ai.model.SuggestionInput;
import com.xjy.ai.model.SuggestionPromptVO;
import com.xjy.ai.model.SuggestionResultMessage;
import com.xjy.ai.model.SuggestionResultMessage.SuggestionResultItem;
import com.xjy.ai.model.SuggestionTaskMessage;
import com.xjy.ai.service.SuggestionAnalysisService;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.mq.ReliableConsumer;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 建议生成消费者：消费 suggestion-task，读取 data-service 分析输入，执行多因子加权分析，
 * 生成 ADJ-* 编号与状态并回发 suggestion-result；业务键幂等 + 重试 + 死信（UH-18）。
 * AI 结论仅为建议，不修改任何课程数据（INV-05 上游保障）。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 SuggestionPromptVO、#4.4 suggestion-task/result。
 */
@Service
public class SuggestionConsumer {

    private static final int MAX_ATTEMPTS = 3;
    private static final DateTimeFormatter ADJ_DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String RESULT_STATUS_COMPLETED = "COMPLETED";
    private static final String SUGGESTION_STATUS_PENDING = "待确认";

    private final ObjectMapper objectMapper;
    private final SuggestionInputClient suggestionInputClient;
    private final SuggestionAnalysisService suggestionAnalysisService;
    private final MessagePublisher messagePublisher;
    private final ReliableConsumer reliableConsumer;
    private final Clock clock;

    public SuggestionConsumer(ObjectMapper objectMapper,
                              SuggestionInputClient suggestionInputClient,
                              SuggestionAnalysisService suggestionAnalysisService,
                              IdempotentGuard idempotentGuard, MessagePublisher messagePublisher,
                              Clock clock) {
        this.objectMapper = objectMapper;
        this.suggestionInputClient = suggestionInputClient;
        this.suggestionAnalysisService = suggestionAnalysisService;
        this.messagePublisher = messagePublisher;
        this.reliableConsumer =
                new ReliableConsumer(idempotentGuard, messagePublisher, MAX_ATTEMPTS);
        this.clock = clock;
    }

    /** MQ 入口：按任务编码幂等消费。 */
    public void consume(String payload) {
        SuggestionTaskMessage task = parse(payload);
        reliableConsumer.consume(MqTopic.SUGGESTION_TASK, task.taskId(), payload,
                ignored -> handle(task));
    }

    private void handle(SuggestionTaskMessage task) {
        SuggestionInput input = suggestionInputClient.fetch(task.periodType(), task.periodValue());
        if (input == null) {
            throw new IllegalStateException("建议分析输入不可用：" + task.taskId());
        }
        List<SuggestionPromptVO> prompts =
                suggestionAnalysisService.prompts(task, input);
        List<SuggestionResultItem> items = toResultItems(prompts);
        publishResult(task.taskId(), items);
    }

    /** 系统生成 ADJ-* 编号与状态；dataTags/confidence 可选留空（提示词不强制输出）。 */
    private List<SuggestionResultItem> toResultItems(List<SuggestionPromptVO> prompts) {
        String date = LocalDate.now(clock).format(ADJ_DATE);
        List<SuggestionResultItem> items = new ArrayList<>(prompts.size());
        for (int index = 0; index < prompts.size(); index++) {
            SuggestionPromptVO prompt = prompts.get(index);
            items.add(new SuggestionResultItem(
                    "ADJ-" + date + "-" + String.format("%03d", index + 1),
                    prompt.recommendedType(), prompt.level(), prompt.title(), prompt.desc(),
                    prompt.accordingTo(), List.of(), null, SUGGESTION_STATUS_PENDING));
        }
        return items;
    }

    private void publishResult(String taskId, List<SuggestionResultItem> items) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(new SuggestionResultMessage(taskId,
                    RESULT_STATUS_COMPLETED, items));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("建议结果序列化失败：" + taskId, ex);
        }
        messagePublisher.publish(MqTopic.SUGGESTION_RESULT, taskId, payload);
    }

    private SuggestionTaskMessage parse(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("建议生成任务消息为空");
        }
        try {
            SuggestionTaskMessage task =
                    objectMapper.readValue(payload, SuggestionTaskMessage.class);
            if (task.taskId() == null || task.taskId().isBlank()) {
                throw new IllegalArgumentException("建议生成任务消息缺少任务编码");
            }
            return task;
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("建议生成任务消息解析失败："
                    + ex.getOriginalMessage(), ex);
        }
    }
}
