package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.model.TaskProgressVO;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 建议生成任务进度存储（Redis，TTL 7 天）：前端轮询进度，完成/失败状态显式。
 * Implements: spec.md#REQ-19、NFR-04；plan.md#3.2 `/api/v1/suggestions/tasks/{taskId}`。
 */
@Component
public class SuggestionTaskStore {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_FAILED = "FAILED";

    private static final String KEY_PREFIX = "suggestion:task:";
    private static final Duration TTL = Duration.ofDays(7);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public SuggestionTaskStore(StringRedisTemplate redisTemplate, ObjectMapper objectMapper,
                               Clock clock) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public void createPending(String taskId) {
        save(new TaskProgressVO(taskId, STATUS_PENDING, 0,
                "任务已提交，等待分析", LocalDateTime.now(clock).toString()));
    }

    public void update(String taskId, String status, int progressPercent, String message) {
        TaskProgressVO current = find(taskId);
        String createdAt = current == null ? LocalDateTime.now(clock).toString()
                : current.createdAt();
        save(new TaskProgressVO(taskId, status, progressPercent, message, createdAt));
    }

    public TaskProgressVO find(String taskId) {
        String json = redisTemplate.opsForValue().get(KEY_PREFIX + taskId);
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, TaskProgressVO.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("建议任务进度解析失败: " + taskId, ex);
        }
    }

    public void delete(String taskId) {
        redisTemplate.delete(KEY_PREFIX + taskId);
    }

    private void save(TaskProgressVO progress) {
        try {
            redisTemplate.opsForValue().set(KEY_PREFIX + progress.taskId(),
                    objectMapper.writeValueAsString(progress), TTL);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("建议任务进度序列化失败: " + progress.taskId(), ex);
        }
    }
}
