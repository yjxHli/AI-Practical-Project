package com.xjy.user.job;

import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.model.OperationLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审计日志 90 天清理 Job 测试（T037）。
 * Implements: spec.md#REQ-64、AC-66；plan.md#4.4 定时任务 ②。
 */
class AuditCleanupJobTest {

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);
    private final Clock clock =
            Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final AuditCleanupJob auditCleanupJob = new AuditCleanupJob(operationLogMapper, clock);

    @Test
    @DisplayName("REQ-64 90 天边界：仅删除早于 90 天的记录（第 90 天内保留）")
    void cleanup_deletesOnlyRecordsOlderThan90Days() {
        when(operationLogMapper.delete(any())).thenReturn(3);

        int deleted = auditCleanupJob.cleanup();

        assertThat(deleted).isEqualTo(3);
        Wrapper<OperationLog> wrapper = capturedDeleteWrapper();
        assertThat(wrapper.getSqlSegment()).contains("operate_time").contains("<");
        assertThat(((AbstractWrapper<?, ?, ?>) wrapper).getParamNameValuePairs().values())
                .contains(LocalDateTime.of(2026, 8, 29, 10, 0));
    }

    @Test
    @DisplayName("REQ-64 无超期记录：删除量为 0 也正常返回")
    void cleanup_withoutExpiredRecords_returnsZero() {
        when(operationLogMapper.delete(any())).thenReturn(0);

        assertThat(auditCleanupJob.cleanup()).isZero();
    }

    @SuppressWarnings("unchecked")
    private Wrapper<OperationLog> capturedDeleteWrapper() {
        ArgumentCaptor<Wrapper<OperationLog>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(operationLogMapper).delete(captor.capture());
        return captor.getValue();
    }
}
