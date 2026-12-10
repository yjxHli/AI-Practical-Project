package com.xjy.data.service;

import com.xjy.data.mapper.ImportResultMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.mq.IdempotentGuard;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 打标失败重试服务测试：仅失败任务可重试，状态转分析中并重新投递打标任务。
 * Implements: spec.md#REQ-56、AC-57、AC-84、INV-07；plan.md#3.2 POST /imports/tasks/{id}/ai-tagging/retry。
 */
class TaggingRetryServiceTest {

    private final ImportTaskMapper importTaskMapper = mock(ImportTaskMapper.class);
    private final ImportResultMapper importResultMapper = mock(ImportResultMapper.class);
    private final TaggingDispatchService taggingDispatchService = mock(TaggingDispatchService.class);
    private final IdempotentGuard idempotentGuard = mock(IdempotentGuard.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-28T02:00:00Z"), ZoneOffset.UTC);
    private TaggingRetryService service;

    @BeforeEach
    void setUp() {
        service = new TaggingRetryService(importTaskMapper, importResultMapper,
                new ImportTaskStateMachine(), taggingDispatchService, idempotentGuard, clock);
    }

    @Test
    @DisplayName("AC-57 失败任务重试：释放批次幂等标记后重新投递，避免被当作重复消息丢弃")
    void ac57_retryFailedTask_releasesIdempotentKeysAndDispatchesAgain() {
        when(importTaskMapper.findTaskById(5L)).thenReturn(new ImportTaskMapper.TaskSummary(
                5L, "IMP-20261128-005", "jobs.xlsx", "/tmp/jobs.xlsx", 25L, 100, "FAILED"));
        when(importResultMapper.countValidRecords(5L)).thenReturn(90L);

        service.retry(5L);

        verify(idempotentGuard).release("ai-tagging-task:IMP-20261128-005#5");
        verify(idempotentGuard).release("ai-tagging-result:IMP-20261128-005#5");
        verify(importTaskMapper).updateStatus(5L, "ANALYZING", LocalDateTime.now(clock));
        verify(taggingDispatchService).dispatch(5L, "IMP-20261128-005", 100, 90);
    }

    @Test
    @DisplayName("AC-57 仅失败任务可重试：分析中/已完成任务显式 409，不重复投递")
    void ac57_retryNonFailedTask_conflict() {
        when(importTaskMapper.findTaskById(5L)).thenReturn(new ImportTaskMapper.TaskSummary(
                5L, "IMP-20261128-005", "jobs.xlsx", null, 25L, 100, "ANALYZING"));

        assertThatThrownBy(() -> service.retry(5L))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).getErrorCode())
                        .isEqualTo(ErrorCode.CONFLICT));

        verify(importTaskMapper, never()).updateStatus(anyLong(), any(), any());
        verifyNoInteractions(taggingDispatchService);
    }

    @Test
    @DisplayName("AC-57 任务不存在：显式 404，不投递打标任务")
    void ac57_retryMissingTask_notFound() {
        when(importTaskMapper.findTaskById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.retry(9L))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).getErrorCode())
                        .isEqualTo(ErrorCode.NOT_FOUND));

        verifyNoInteractions(taggingDispatchService);
    }

    @Test
    @DisplayName("AC-84 重试投递失败显式暴露（不吞异常），便于再次重试")
    void ac84_dispatchFailureExposed() {
        when(importTaskMapper.findTaskById(5L)).thenReturn(new ImportTaskMapper.TaskSummary(
                5L, "IMP-20261128-005", "jobs.xlsx", null, 25L, 100, "FAILED"));
        when(importResultMapper.countValidRecords(5L)).thenReturn(90L);
        org.mockito.Mockito.doThrow(new IllegalStateException("MQ 不可用"))
                .when(taggingDispatchService).dispatch(5L, "IMP-20261128-005", 100, 90);

        assertThatThrownBy(() -> service.retry(5L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MQ 不可用");
    }
}
