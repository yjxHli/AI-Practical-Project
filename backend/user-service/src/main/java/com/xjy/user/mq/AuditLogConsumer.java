package com.xjy.user.mq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.mq.MqTopic;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.OperationLog;
import com.xjy.user.model.SysAccount;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/**
 * 审计日志消费者：解析网关 audit-log 消息（账号/时间/内容），按业务键（traceId）幂等落库 operation_log。
 * 消息体非法或落库失败显式抛出，交由 MQ 重试/死信（不静默丢弃）。
 * Implements: spec.md#REQ-64、AC-66；plan.md#4.3 审计、plan.md#1.2 UH-18。
 */
@Component
public class AuditLogConsumer {

    private static final String LOG_TYPE_OPERATION = "OPERATION";

    private final OperationLogMapper operationLogMapper;
    private final SysAccountMapper accountMapper;
    private final IdempotentConsumer idempotentConsumer;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AuditLogConsumer(OperationLogMapper operationLogMapper, SysAccountMapper accountMapper,
                            IdempotentConsumer idempotentConsumer, ObjectMapper objectMapper,
                            Clock clock) {
        this.operationLogMapper = operationLogMapper;
        this.accountMapper = accountMapper;
        this.idempotentConsumer = idempotentConsumer;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public void consume(String payload) {
        AuditMessage message = parse(payload);
        if (message.traceId() == null || message.traceId().isBlank()) {
            throw new IllegalArgumentException("审计消息缺少业务键 traceId");
        }
        if (message.operation() == null || message.operation().isBlank()) {
            throw new IllegalArgumentException("审计消息缺少操作内容");
        }
        if (!idempotentConsumer.firstDelivery(MqTopic.AUDIT_LOG, message.traceId())) {
            return;
        }
        try {
            operationLogMapper.insert(toEntity(message));
        } catch (RuntimeException ex) {
            idempotentConsumer.release(MqTopic.AUDIT_LOG, message.traceId());
            throw ex;
        }
    }

    private AuditMessage parse(String payload) {
        try {
            AuditMessage message = objectMapper.readValue(payload, AuditMessage.class);
            if (message == null) {
                throw new IllegalArgumentException("审计消息体为空");
            }
            return message;
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("审计消息体解析失败", ex);
        }
    }

    private OperationLog toEntity(AuditMessage message) {
        OperationLog log = new OperationLog();
        log.setLogType(LOG_TYPE_OPERATION);
        log.setAccountId(message.userId());
        SysAccount account = accountMapper.selectById(message.userId());
        if (account != null) {
            log.setAccountName(account.getAccountName());
            log.setEmployeeNo(account.getEmployeeNo());
        }
        log.setOperateTime(occurredAt(message.occurredAt()));
        log.setOperateContent(message.operation());
        log.setRequestPath(message.path());
        log.setTraceId(message.traceId());
        return log;
    }

    private LocalDateTime occurredAt(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("审计消息缺少操作时间");
        }
        try {
            return LocalDateTime.ofInstant(Instant.parse(value), clock.getZone());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("审计消息操作时间格式非法：" + value, ex);
        }
    }

    /**
     * 网关 audit-log 消息体（AuditFilter#AuditMessage 的消费端映射）。
     */
    record AuditMessage(long userId, String operation, String method, String path,
                        String traceId, String occurredAt) {
    }
}
