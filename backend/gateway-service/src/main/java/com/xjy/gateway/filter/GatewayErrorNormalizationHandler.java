package com.xjy.gateway.filter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.trace.TraceContext;
import com.xjy.web.ErrorCode;
import com.xjy.web.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.ConnectException;

/**
 * 网关错误码归一：未知路径/下游不可用/网关系统异常统一输出 Result{code,message,data,traceId}。
 * Implements: plan.md#3.2 统一响应与状态码策略；plan.md#4.1 Fail-Fast；spec.md#INV-07。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayErrorNormalizationHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorNormalizationHandler.class);

    private final ObjectMapper objectMapper;

    public GatewayErrorNormalizationHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        ServerHttpResponse response = exchange.getResponse();
        if (response.isCommitted()) {
            return Mono.error(ex);
        }
        ErrorCode errorCode = resolveErrorCode(ex);
        String traceId = resolveTraceId(exchange);
        if (errorCode.getHttpStatus() >= 500) {
            log.error("网关异常已归一 code={}, traceId={}, path={}",
                    errorCode.getCode(), traceId, exchange.getRequest().getURI().getPath(), ex);
        } else {
            log.warn("网关请求失败已归一 code={}, traceId={}, path={}",
                    errorCode.getCode(), traceId, exchange.getRequest().getURI().getPath());
        }

        response.setStatusCode(HttpStatus.valueOf(errorCode.getHttpStatus()));
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set(TraceContext.HEADER_NAME, traceId);
        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(
                    Result.failure(errorCode, errorCode.getMessage(), traceId));
        } catch (JsonProcessingException serializationFailure) {
            return Mono.error(serializationFailure);
        }
        DataBuffer buffer = response.bufferFactory().wrap(body);
        return response.writeWith(Mono.just(buffer));
    }

    private ErrorCode resolveErrorCode(Throwable ex) {
        if (ex instanceof ResponseStatusException statusException) {
            return switch (statusException.getStatusCode().value()) {
                case 400 -> ErrorCode.PARAM_INVALID;
                case 401 -> ErrorCode.UNAUTHORIZED;
                case 403 -> ErrorCode.FORBIDDEN;
                case 404 -> ErrorCode.NOT_FOUND;
                case 413 -> ErrorCode.PAYLOAD_TOO_LARGE;
                case 429 -> ErrorCode.TOO_MANY_REQUESTS;
                case 503 -> ErrorCode.SERVICE_UNAVAILABLE;
                default -> ErrorCode.INTERNAL_ERROR;
            };
        }
        if (hasCause(ex, ConnectException.class)) {
            return ErrorCode.SERVICE_UNAVAILABLE;
        }
        return ErrorCode.INTERNAL_ERROR;
    }

    private boolean hasCause(Throwable ex, Class<? extends Throwable> expectedType) {
        Throwable current = ex;
        while (current != null) {
            if (expectedType.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private String resolveTraceId(ServerWebExchange exchange) {
        Object traceId = exchange.getAttributes().get(TraceIdGlobalFilter.TRACE_ID_EXCHANGE_ATTR);
        if (traceId != null) {
            return traceId.toString();
        }
        String headerTraceId = exchange.getRequest().getHeaders().getFirst(TraceContext.HEADER_NAME);
        if (headerTraceId != null && !headerTraceId.isBlank()) {
            return headerTraceId;
        }
        return TraceContext.generateTraceId();
    }
}
