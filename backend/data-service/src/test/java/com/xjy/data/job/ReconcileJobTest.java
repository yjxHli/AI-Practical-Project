package com.xjy.data.job;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.TaskProgressVO;
import com.xjy.data.service.TaggingDispatchService;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T260：最终一致对账 Job 测试（AD-08）。
 * 打标/建议任务状态对账、悬挂任务显式告警与重投、补偿留痕可审计。
 * Implements: plan.md#1.4 AD-08、#4.1 MQ 可靠性、#4.4 定时任务 ⑥。
 */
@DisplayName("ReconcileJob 最终一致对账（AD-08）")
class ReconcileJobTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-15T02:00:00Z"), ZoneId.of("Asia/Shanghai"));

    private ImportTaskMapper importTaskMapper;
    private TaggingDispatchService taggingDispatchService;
    private IdempotentGuard idempotentGuard;
    private StringRedisTemplate redisTemplate;
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOps = mock(ValueOperations.class);
    private MessagePublisher messagePublisher;
    private ObjectMapper objectMapper;
    private ReconcileJob job;

    @BeforeEach
    void setUp() {
        importTaskMapper = mock(ImportTaskMapper.class);
        taggingDispatchService = mock(TaggingDispatchService.class);
        idempotentGuard = mock(IdempotentGuard.class);
        redisTemplate = mock(StringRedisTemplate.class);
        messagePublisher = mock(MessagePublisher.class);
        objectMapper = new ObjectMapper();
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        job = new ReconcileJob(importTaskMapper, taggingDispatchService, idempotentGuard,
                redisTemplate, messagePublisher, objectMapper, CLOCK);
    }

    @Test
    @DisplayName("AD-08 悬挂打标任务：显式告警并重投打标任务（含有效记录数），补偿写入审计")
    void reconcileStaleTaggingTask() {
        LocalDateTime cutoff = LocalDateTime.now(CLOCK).minusMinutes(30);
        when(importTaskMapper.findStaleAnalyzing(cutoff)).thenReturn(List.of(
                new ImportTaskMapper.StaleAnalyzingTask(5L, "IMP-20261130-001", 10)));
        when(importTaskMapper.countValidRecords(5L)).thenReturn(8L);
        when(redisTemplate.keys("suggestion:task:*")).thenReturn(Set.of());

        int redispatched = job.run();

        assertThat(redispatched).isEqualTo(1);
        verify(taggingDispatchService).dispatch(5L, "IMP-20261130-001", 10, 8);
        verify(messagePublisher).publish(eq(MqTopic.AUDIT_LOG), anyString(), anyString());
    }

    @Test
    @DisplayName("AD-08 无悬挂任务：不重投、不伪造告警")
    void reconcileNoStaleTasks() {
        LocalDateTime cutoff = LocalDateTime.now(CLOCK).minusMinutes(30);
        when(importTaskMapper.findStaleAnalyzing(cutoff)).thenReturn(List.of());
        when(redisTemplate.keys("suggestion:task:*")).thenReturn(Set.of());

        int redispatched = job.run();

        assertThat(redispatched).isZero();
        verify(taggingDispatchService, never()).dispatch(
                org.mockito.ArgumentMatchers.anyLong(), anyString(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
        verify(messagePublisher, never()).publish(eq(MqTopic.AUDIT_LOG), anyString(), anyString());
    }

    @Test
    @DisplayName("AD-08 悬挂建议任务：超时仍 PENDING/RUNNING 标记失败并显式告警，新鲜的进度不动")
    void reconcileStaleSuggestionTask() throws Exception {
        LocalDateTime cutoff = LocalDateTime.now(CLOCK).minusMinutes(30);
        when(importTaskMapper.findStaleAnalyzing(cutoff)).thenReturn(List.of());
        String staleKey = "suggestion:task:SUG-1";
        String freshKey = "suggestion:task:SUG-2";
        when(redisTemplate.keys("suggestion:task:*")).thenReturn(Set.of(staleKey, freshKey));
        TaskProgressVO stale = new TaskProgressVO("SUG-1", "RUNNING", 40,
                "执行中", LocalDateTime.now(CLOCK).minusHours(2).toString());
        TaskProgressVO fresh = new TaskProgressVO("SUG-2", "RUNNING", 60,
                "执行中", LocalDateTime.now(CLOCK).minusMinutes(10).toString());
        when(valueOps.get(staleKey)).thenReturn(objectMapper.writeValueAsString(stale));
        when(valueOps.get(freshKey)).thenReturn(objectMapper.writeValueAsString(fresh));

        job.run();

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(valueOps).set(eq(staleKey), payload.capture(), eq(Duration.ofDays(7)));
        TaskProgressVO failed = objectMapper.readValue(payload.getValue(), TaskProgressVO.class);
        assertThat(failed.status()).isEqualTo("FAILED");
        assertThat(failed.message()).contains("对账");
        verify(valueOps, never()).set(eq(freshKey), anyString(), eq(Duration.ofDays(7)));
        verify(messagePublisher, times(1)).publish(eq(MqTopic.AUDIT_LOG), anyString(), anyString());
    }

    @Test
    @DisplayName("AD-08 重投失败：不中断对账，显式记录失败补偿")
    void reconcileRedispatchFailureIsAudited() {
        LocalDateTime cutoff = LocalDateTime.now(CLOCK).minusMinutes(30);
        when(importTaskMapper.findStaleAnalyzing(cutoff)).thenReturn(List.of(
                new ImportTaskMapper.StaleAnalyzingTask(6L, "IMP-20261130-002", 4)));
        when(importTaskMapper.countValidRecords(6L)).thenReturn(4L);
        when(redisTemplate.keys("suggestion:task:*")).thenReturn(Set.of());
        org.mockito.Mockito.doThrow(new IllegalStateException("MQ 不可用"))
                .when(taggingDispatchService)
                .dispatch(6L, "IMP-20261130-002", 4, 4);

        int redispatched = job.run();

        assertThat(redispatched).isZero();
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher).publish(eq(MqTopic.AUDIT_LOG), anyString(), payload.capture());
        assertThat(payload.getValue()).contains("重投失败").contains("MQ 不可用");
    }
}
