package com.xjy.data.service;

import com.xjy.data.mapper.ImportResultMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MqTopic;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 打标失败重试：仅“失败”任务可重试 → 状态转“分析中”并重新投递 ai-tagging-task；
 * 投递异常显式抛出，事务回滚保持“失败”状态以便再次重试。
 * Implements: spec.md#REQ-56、AC-57、AC-84、INV-07；plan.md#3.2 POST /imports/tasks/{id}/ai-tagging/retry。
 */
@Service
public class TaggingRetryService {

    private static final String STATUS_FAILED = ImportTaskStateMachine.Status.FAILED.name();
    private static final String STATUS_ANALYZING = ImportTaskStateMachine.Status.ANALYZING.name();

    private final ImportTaskMapper importTaskMapper;
    private final ImportResultMapper importResultMapper;
    private final ImportTaskStateMachine importTaskStateMachine;
    private final TaggingDispatchService taggingDispatchService;
    private final IdempotentGuard idempotentGuard;
    private final Clock clock;

    public TaggingRetryService(ImportTaskMapper importTaskMapper,
                               ImportResultMapper importResultMapper,
                               ImportTaskStateMachine importTaskStateMachine,
                               TaggingDispatchService taggingDispatchService,
                               IdempotentGuard idempotentGuard,
                               Clock clock) {
        this.importTaskMapper = importTaskMapper;
        this.importResultMapper = importResultMapper;
        this.importTaskStateMachine = importTaskStateMachine;
        this.taggingDispatchService = taggingDispatchService;
        this.idempotentGuard = idempotentGuard;
        this.clock = clock;
    }

    @Transactional
    public void retry(long taskId) {
        ImportTaskMapper.TaskSummary task = importTaskMapper.findTaskById(taskId);
        if (task == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: " + taskId);
        }
        if (!STATUS_FAILED.equals(task.status())) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "仅失败任务可重试打标，当前状态=" + task.status());
        }
        importTaskStateMachine.assertTransition(task.status(), STATUS_ANALYZING);
        importTaskMapper.updateStatus(taskId, STATUS_ANALYZING, LocalDateTime.now(clock));
        // 人工重试：释放同批次业务键的消费幂等标记，否则重投消息会被判为重复投递直接丢弃。
        String businessKey = TaggingDispatchService.businessKey(task.taskCode(), taskId);
        idempotentGuard.release(MqTopic.AI_TAGGING_TASK.topicName() + ":" + businessKey);
        idempotentGuard.release(MqTopic.AI_TAGGING_RESULT.topicName() + ":" + businessKey);
        int validRecords = Math.toIntExact(importResultMapper.countValidRecords(taskId));
        taggingDispatchService.dispatch(taskId, task.taskCode(),
                task.totalRecords() == null ? 0 : task.totalRecords(), validRecords);
    }
}
