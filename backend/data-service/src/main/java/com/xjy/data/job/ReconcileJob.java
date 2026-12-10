package com.xjy.data.job;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.TaskProgressVO;
import com.xjy.data.service.SuggestionTaskStore;
import com.xjy.data.service.TaggingDispatchService;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xxl.job.core.handler.annotation.XxlJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

/**
 * 最终一致对账 Job（XXL-Job ⑥）：任务表状态与 MQ 消息对账。
 * ①导入任务长时间停留在分析中（疑似消息丢失/已进死信）→ 释放消费幂等键后重投打标任务；
 * ②建议生成任务长时间停留在 PENDING/RUNNING（进度键未更新）→ 显式告警并标记失败，避免前端无限轮询；
 * 每次补偿均写入审计日志，可追溯。taggingRetryScanJob 复用①做 10 分钟快线对账。
 * Implements: plan.md#1.4 AD-08、#4.1 MQ 可靠性、#4.4 定时任务 ⑥。
 */
@Component
public class ReconcileJob {

    private static final Logger log = LoggerFactory.getLogger(ReconcileJob.class);
    private static final Duration STALE_AFTER = Duration.ofMinutes(30);
    private static final String SUGGESTION_KEY_PATTERN = "suggestion:task:*";
    private static final Duration SUGGESTION_TTL = Duration.ofDays(7);
    private static final String AUDIT_PATH = "/job/reconcile";
    private static final String AUDIT_METHOD = "RECONCILE";

    private final ImportTaskMapper importTaskMapper;
    private final TaggingDispatchService taggingDispatchService;
    private final IdempotentGuard idempotentGuard;
    private final StringRedisTemplate redisTemplate;
    private final MessagePublisher messagePublisher;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ReconcileJob(ImportTaskMapper importTaskMapper,
                        TaggingDispatchService taggingDispatchService,
                        IdempotentGuard idempotentGuard,
                        StringRedisTemplate redisTemplate, MessagePublisher messagePublisher,
                        ObjectMapper objectMapper, Clock clock) {
        this.importTaskMapper = importTaskMapper;
        this.taggingDispatchService = taggingDispatchService;
        this.idempotentGuard = idempotentGuard;
        this.redisTemplate = redisTemplate;
        this.messagePublisher = messagePublisher;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @XxlJob("reconcileJob")
    public void reconcileJob() {
        int redispatched = run();
        log.info("最终一致对账完成：redispatchTaggingTasks={}", redispatched);
    }

    /** 执行一次对账，返回重投的打标任务数（建议任务超时统一标记失败）。 */
    public int run() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minus(STALE_AFTER);
        int redispatched = reconcileTaggingTasks(cutoff);
        reconcileSuggestionTasks(cutoff);
        return redispatched;
    }

    /** 快线对账入口（taggingRetryScanJob，每 10 分钟）：仅重投悬挂的打标任务。 */
    public int reconcileStaleTaggingTasks() {
        return reconcileTaggingTasks(LocalDateTime.now(clock).minus(STALE_AFTER));
    }

    private int reconcileTaggingTasks(LocalDateTime cutoff) {
        int redispatched = 0;
        for (ImportTaskMapper.StaleAnalyzingTask task : importTaskMapper.findStaleAnalyzing(cutoff)) {
            int total = task.totalRecords() == null ? 0 : task.totalRecords();
            int valid = (int) importTaskMapper.countValidRecords(task.id());
            String businessKey = TaggingDispatchService.businessKey(task.taskCode(), task.id());
            // 重投前释放幂等键，否则 ai-service/data-service 会把重投消息当作重复投递直接丢弃。
            idempotentGuard.release(MqTopic.AI_TAGGING_TASK.topicName() + ":" + businessKey);
            idempotentGuard.release(MqTopic.AI_TAGGING_RESULT.topicName() + ":" + businessKey);
            try {
                taggingDispatchService.dispatch(task.id(), task.taskCode(), total, valid);
                redispatched++;
                log.error("对账发现悬挂打标任务，已重投：taskCode={}, businessKey={}",
                        task.taskCode(), businessKey);
                publishAudit("悬挂打标任务已重投：taskCode=" + task.taskCode());
            } catch (RuntimeException ex) {
                log.error("对账重投打标任务失败：taskCode={}, businessKey={}",
                        task.taskCode(), businessKey, ex);
                publishAudit("悬挂打标任务重投失败：taskCode=" + task.taskCode()
                        + "，原因=" + ex.getMessage());
            }
        }
        return redispatched;
    }

    private void reconcileSuggestionTasks(LocalDateTime cutoff) {
        Set<String> keys = redisTemplate.keys(SUGGESTION_KEY_PATTERN);
        if (keys == null) {
            return;
        }
        for (String key : keys) {
            String json = redisTemplate.opsForValue().get(key);
            if (json == null || json.isBlank()) {
                continue;
            }
            TaskProgressVO progress;
            try {
                progress = objectMapper.readValue(json, TaskProgressVO.class);
            } catch (JsonProcessingException ex) {
                log.error("对账发现建议任务进度损坏：key={}", key, ex);
                publishAudit("建议任务进度数据损坏：key=" + key);
                continue;
            }
            if (!isStale(progress, cutoff)) {
                continue;
            }
            TaskProgressVO failed = new TaskProgressVO(progress.taskId(),
                    SuggestionTaskStore.STATUS_FAILED, progress.progressPercent(),
                    "对账：任务超时未完成，已标记失败", progress.createdAt());
            try {
                redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(failed),
                        SUGGESTION_TTL);
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("建议任务对账结果序列化失败：" + key, ex);
            }
            log.error("对账发现悬挂建议任务，已标记失败：taskId={}", progress.taskId());
            publishAudit("悬挂建议任务已标记失败：taskId=" + progress.taskId());
        }
    }

    private static boolean isStale(TaskProgressVO progress, LocalDateTime cutoff) {
        boolean inFlight = SuggestionTaskStore.STATUS_PENDING.equals(progress.status())
                || SuggestionTaskStore.STATUS_RUNNING.equals(progress.status());
        if (!inFlight || progress.createdAt() == null) {
            return false;
        }
        try {
            return LocalDateTime.parse(progress.createdAt()).isBefore(cutoff);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private void publishAudit(String operation) {
        String businessKey = "RECONCILE-" + UUID.randomUUID();
        ReconcileAuditMessage message = new ReconcileAuditMessage(0L, operation, AUDIT_METHOD,
                AUDIT_PATH, businessKey, Instant.now(clock).toString());
        try {
            messagePublisher.publish(MqTopic.AUDIT_LOG, businessKey,
                    objectMapper.writeValueAsString(message));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("对账审计消息序列化失败", ex);
        } catch (RuntimeException ex) {
            log.error("对账审计发送失败 operation={}", operation, ex);
        }
    }

    private record ReconcileAuditMessage(long userId, String operation, String method, String path,
                                         String traceId, String occurredAt) {
    }
}
