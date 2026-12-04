package com.xjy.user.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.mq.MqTopic;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.OperationLog;
import com.xjy.user.model.SysAccount;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 网关审计消息消费测试（T035）。
 * Implements: spec.md#REQ-64、AC-66；plan.md#4.3 审计、#1.2 UH-18。
 */
class AuditLogConsumerTest {

    private static final String PAYLOAD = """
            {"userId":7,"operation":"新建账号","method":"POST",
             "path":"/api/v1/admin/accounts","traceId":"trace-1",
             "occurredAt":"2026-11-27T02:00:00Z"}
            """;

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);
    private final SysAccountMapper accountMapper = mock(SysAccountMapper.class);
    private final IdempotentConsumer idempotentConsumer = mock(IdempotentConsumer.class);
    private final Clock clock =
            Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final AuditLogConsumer consumer = new AuditLogConsumer(operationLogMapper, accountMapper,
            idempotentConsumer, new ObjectMapper(), clock);

    @Test
    @DisplayName("AC-66 审计消息消费：账号、时间、内容落库")
    void ac66_consume_persistsAccountTimeAndContent() {
        when(idempotentConsumer.firstDelivery(MqTopic.AUDIT_LOG, "trace-1")).thenReturn(true);
        SysAccount account = new SysAccount();
        account.setId(7L);
        account.setAccountName("zhangsan");
        account.setEmployeeNo("E001");
        when(accountMapper.selectById(7L)).thenReturn(account);

        consumer.consume(PAYLOAD);

        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(operationLogMapper).insert(captor.capture());
        OperationLog saved = captor.getValue();
        assertThat(saved.getLogType()).isEqualTo("OPERATION");
        assertThat(saved.getAccountId()).isEqualTo(7L);
        assertThat(saved.getAccountName()).isEqualTo("zhangsan");
        assertThat(saved.getEmployeeNo()).isEqualTo("E001");
        assertThat(saved.getOperateContent()).isEqualTo("新建账号");
        assertThat(saved.getRequestPath()).isEqualTo("/api/v1/admin/accounts");
        assertThat(saved.getTraceId()).isEqualTo("trace-1");
        assertThat(saved.getOperateTime()).isEqualTo(LocalDateTime.of(2026, 11, 27, 10, 0));
    }

    @Test
    @DisplayName("AC-66 重复投递幂等：同一业务键仅落一条")
    void ac66_duplicateDelivery_insertsOnce() {
        when(idempotentConsumer.firstDelivery(MqTopic.AUDIT_LOG, "trace-1")).thenReturn(true, false);

        consumer.consume(PAYLOAD);
        consumer.consume(PAYLOAD);

        verify(operationLogMapper, times(1)).insert(any(OperationLog.class));
    }

    @Test
    @DisplayName("AC-66 落库失败显式抛出并释放幂等键，等待重试")
    void insertFailure_releasesIdempotencyKey() {
        when(idempotentConsumer.firstDelivery(MqTopic.AUDIT_LOG, "trace-1")).thenReturn(true);
        when(operationLogMapper.insert(any(OperationLog.class)))
                .thenThrow(new IllegalStateException("数据库不可用"));

        assertThatThrownBy(() -> consumer.consume(PAYLOAD))
                .isInstanceOf(IllegalStateException.class);

        verify(idempotentConsumer).release(MqTopic.AUDIT_LOG, "trace-1");
    }

    @Test
    @DisplayName("AC-66 消息体非法：显式失败，不静默丢弃")
    void invalidPayload_failsExplicitly() {
        assertThatThrownBy(() -> consumer.consume("not-json"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(operationLogMapper);
    }

    @Test
    @DisplayName("AC-66 缺少业务键 traceId：显式失败")
    void missingTraceId_failsExplicitly() {
        when(idempotentConsumer.firstDelivery(eq(MqTopic.AUDIT_LOG), any())).thenReturn(true);

        assertThatThrownBy(() -> consumer.consume("""
                {"userId":7,"operation":"新建账号","method":"POST",
                 "path":"/api/v1/admin/accounts","traceId":"","occurredAt":"2026-11-27T02:00:00Z"}
                """))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(operationLogMapper);
    }
}
