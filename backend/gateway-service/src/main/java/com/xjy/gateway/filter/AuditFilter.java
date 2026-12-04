package com.xjy.gateway.filter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.auth.UserHeaders;
import com.xjy.gateway.config.AuditPathMapping;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Optional;

/**
 * 网关审计拦截：命中路径映射后向 audit-log Topic 推送（账号/时间/内容），非审计路径不产生消息。
 * Implements: plan.md#4.3 审计（唯一产生点在网关）；spec.md#REQ-64、AC-66。
 */
@Component
public class AuditFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(AuditFilter.class);

    private final AuditPathMapping auditPathMapping;
    private final MessagePublisher messagePublisher;
    private final ObjectMapper objectMapper;

    public AuditFilter(AuditPathMapping auditPathMapping, MessagePublisher messagePublisher,
                       ObjectMapper objectMapper) {
        this.auditPathMapping = auditPathMapping;
        this.messagePublisher = messagePublisher;
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        HttpMethod httpMethod = exchange.getRequest().getMethod();
        String method = httpMethod == null ? "" : httpMethod.name();
        String path = exchange.getRequest().getURI().getPath();
        Optional<String> operation = auditPathMapping.resolve(method, path);
        if (operation.isEmpty()) {
            return chain.filter(exchange);
        }
        publishAuditMessage(exchange, operation.get(), method, path);
        return chain.filter(exchange);
    }

    private void publishAuditMessage(ServerWebExchange exchange, String operation, String method,
                                     String path) {
        String traceId = resolveTraceId(exchange);
        String userIdHeader = exchange.getRequest().getHeaders().getFirst(UserHeaders.USER_ID);
        if (userIdHeader == null) {
            log.error("审计拦截缺少用户上下文，审计消息未生成 operation={}, path={}, traceId={}",
                    operation, path, traceId);
            return;
        }
        try {
            AuditMessage message = new AuditMessage(Long.parseLong(userIdHeader), operation, method, path,
                    traceId, Instant.now().toString());
            messagePublisher.publish(MqTopic.AUDIT_LOG, traceId,
                    objectMapper.writeValueAsString(message));
        } catch (JsonProcessingException | RuntimeException ex) {
            log.error("审计消息发送失败（操作已执行，需告警补偿） operation={}, path={}, traceId={}",
                    operation, path, traceId, ex);
        }
    }

    private String resolveTraceId(ServerWebExchange exchange) {
        Object traceId = exchange.getAttributes().get(TraceIdGlobalFilter.TRACE_ID_EXCHANGE_ATTR);
        return traceId == null ? null : traceId.toString();
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }

    /**
     * 审计消息体：账号（userId）/ 时间 / 操作内容（plan §4.3）。
     */
    record AuditMessage(long userId, String operation, String method, String path,
                        String traceId, String occurredAt) {
    }
}
