package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.context.UserContext;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.trace.TraceContext;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

/**
 * 导入数据版本审计留痕：校验入库完成后把数据版本（导入任务编码）经 audit-log Topic 汇聚 user-service。
 * 审计消息体与网关 {@code AuditFilter} 一致（userId/operation/method/path/traceId/occurredAt），消费端复用同一消费者。
 * Implements: spec.md#REQ-06、AC-55；plan.md#4.3 审计（导入数据版本审计例外）、plan.md#4.4。
 */
@Service
public class ImportAuditService {

    private static final String METHOD_IMPORT = "IMPORT";
    private static final String PATH_PREFIX = "/api/v1/imports/tasks/";

    private final MessagePublisher messagePublisher;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ImportAuditService(MessagePublisher messagePublisher, ObjectMapper objectMapper, Clock clock) {
        this.messagePublisher = messagePublisher;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /**
     * 记录一次导入的数据版本（AC-55）。
     *
     * @param taskId       导入任务主键（审计请求路径定位）
     * @param taskCode     导入任务编码 IMP-YYYYMMDD-NNN（数据版本）
     * @param totalRecords 批次总记录数
     * @param validRecords 批次有效记录数
     */
    public void recordDataVersion(long taskId, String taskCode, int totalRecords, int validRecords) {
        if (taskCode == null || taskCode.isBlank()) {
            throw new IllegalArgumentException("审计留痕缺少数据版本（导入任务编码）");
        }
        UserContext.CurrentUser operator = UserContext.current();
        if (operator == null) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "审计留痕缺少操作人上下文（网关注入 X-User-Id 缺失）");
        }
        String traceId = TraceContext.currentTraceId();
        if (traceId == null || traceId.isBlank()) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "审计留痕缺少 traceId 上下文");
        }
        String operation = "导入数据版本 " + taskCode
                + "（总记录 " + totalRecords + "，有效 " + validRecords + "）";
        AuditMessage message = new AuditMessage(operator.userId(), operation, METHOD_IMPORT,
                PATH_PREFIX + taskId, traceId, Instant.now(clock).toString());
        try {
            messagePublisher.publish(MqTopic.AUDIT_LOG, traceId,
                    objectMapper.writeValueAsString(message));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("导入数据版本审计消息序列化失败：" + taskCode, ex);
        }
    }

    /**
     * 审计消息体（与网关 AuditFilter#AuditMessage 字段一致，供 user-service AuditLogConsumer 消费）。
     */
    record AuditMessage(long userId, String operation, String method, String path,
                        String traceId, String occurredAt) {
    }
}
