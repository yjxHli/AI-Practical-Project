package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.model.SuggestionGenCmd;
import com.xjy.data.model.SuggestionTaskAcceptedVO;
import com.xjy.data.model.SuggestionTaskMessage;
import com.xjy.data.model.TaskProgressVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.StatsCriteria;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * 建议生成任务：校验参数与样本（无数据显式 400，UH-12），投递 suggestion-task 异步执行，
 * 进度写 Redis 供前端轮询；投递失败显式 503 并清理任务键（NFR-04、INV-07）。
 * Implements: spec.md#REQ-19、REQ-20、AC-24、AC-25；plan.md#3.2 `/suggestions/generate`、`/tasks/{taskId}`。
 */
@Service
public class SuggestionGenerateService {

    private final StatsMapper statsMapper;
    private final MessagePublisher messagePublisher;
    private final SuggestionTaskStore taskStore;
    private final ObjectMapper objectMapper;

    public SuggestionGenerateService(StatsMapper statsMapper, MessagePublisher messagePublisher,
                                     SuggestionTaskStore taskStore, ObjectMapper objectMapper) {
        this.statsMapper = statsMapper;
        this.messagePublisher = messagePublisher;
        this.taskStore = taskStore;
        this.objectMapper = objectMapper;
    }

    public SuggestionTaskAcceptedVO generate(SuggestionGenCmd command) {
        DashboardFilter filter = SuggestionCommands.toFilter(command);
        List<String> scopes = SuggestionCommands.scopes(command);
        long sampleSize = statsMapper.countJobs(new StatsCriteria(Scope.EFFECTIVE_JOB,
                filter.periodStart(), filter.periodEnd(), null, null, null));
        if (sampleSize == 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "无可分析数据：所选范围无岗位数据，无法生成建议");
        }

        String taskId = "SUG-" + UUID.randomUUID();
        SuggestionTaskMessage message = new SuggestionTaskMessage(taskId,
                command.academicYear().trim(), command.versionNo().trim(),
                filter.periodType().name(), filter.periodValue(), scopes,
                blankToNull(command.remark()), sampleSize);
        String payload;
        try {
            payload = objectMapper.writeValueAsString(message);
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "建议生成任务序列化失败");
        }
        taskStore.createPending(taskId);
        try {
            messagePublisher.publish(MqTopic.SUGGESTION_TASK, taskId, payload);
        } catch (RuntimeException ex) {
            taskStore.delete(taskId);
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "建议生成任务投递失败，请稍后重试");
        }
        return new SuggestionTaskAcceptedVO(taskId);
    }

    public TaskProgressVO progress(String taskId) {
        TaskProgressVO progress = taskId == null || taskId.isBlank() ? null
                : taskStore.find(taskId.trim());
        if (progress == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "建议生成任务不存在: " + taskId);
        }
        return progress;
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
