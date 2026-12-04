package com.xjy.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.context.UserContext;
import com.xjy.mq.MessagePublishException;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.trace.TraceContext;
import com.xjy.web.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * T088：导入任务审计留痕测试（数据版本记入 audit-log）。
 * Implements: spec.md#REQ-06、AC-55；plan.md#4.3 审计（导入数据版本审计例外）。
 */
class ImportAuditServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-27T02:00:00Z");

    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ImportAuditService service = new ImportAuditService(messagePublisher, objectMapper,
            Clock.fixed(NOW, ZoneId.of("Asia/Shanghai")));

    @AfterEach
    void tearDown() {
        UserContext.clear();
        TraceContext.clear();
    }

    @Test
    @DisplayName("AC-55 导入完成：数据版本（任务编码）记入 audit-log 审计消息")
    void ac55_dataVersionRecordedInAuditLog() throws Exception {
        UserContext.set(new UserContext.CurrentUser(7L, List.of("数据分析员"),
                List.of("数据导入"), "ALL"));
        TraceContext.set("trace-ac55");

        service.recordDataVersion(12L, "IMP-20261127-001", 100, 88);

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher).publish(eq(MqTopic.AUDIT_LOG), eq("trace-ac55"), payload.capture());
        JsonNode message = objectMapper.readTree(payload.getValue());
        assertThat(message.get("userId").asLong()).isEqualTo(7L);
        assertThat(message.get("operation").asText())
                .contains("导入数据版本 IMP-20261127-001")
                .contains("总记录 100")
                .contains("有效 88");
        assertThat(message.get("method").asText()).isEqualTo("IMPORT");
        assertThat(message.get("path").asText()).isEqualTo("/api/v1/imports/tasks/12");
        assertThat(message.get("traceId").asText()).isEqualTo("trace-ac55");
        assertThat(message.get("occurredAt").asText()).isEqualTo(NOW.toString());
    }

    @Test
    @DisplayName("AC-55 缺少数据版本（任务编码）显式拒绝，不产生审计消息")
    void ac55_blankTaskCode_failsFast() {
        UserContext.set(new UserContext.CurrentUser(7L, List.of("数据分析员"),
                List.of("数据导入"), "ALL"));
        TraceContext.set("trace-ac55");

        assertThatThrownBy(() -> service.recordDataVersion(12L, "  ", 100, 88))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("数据版本");
        verify(messagePublisher, never()).publish(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("INV-07 缺少操作人上下文显式失败，不产生审计消息")
    void inv07_missingOperator_failsFast() {
        TraceContext.set("trace-ac55");

        assertThatThrownBy(() -> service.recordDataVersion(12L, "IMP-20261127-001", 100, 88))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("操作人");
        verify(messagePublisher, never()).publish(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("INV-07 审计消息发送失败显式抛出，不静默吞掉")
    void inv07_publishFailure_isExplicit() {
        UserContext.set(new UserContext.CurrentUser(7L, List.of("数据分析员"),
                List.of("数据导入"), "ALL"));
        TraceContext.set("trace-ac55");
        doThrow(new MessagePublishException("broker unavailable", null))
                .when(messagePublisher).publish(any(), anyString(), anyString());

        assertThatThrownBy(() -> service.recordDataVersion(12L, "IMP-20261127-001", 100, 88))
                .isInstanceOf(MessagePublishException.class)
                .hasMessageContaining("broker unavailable");
    }
}
