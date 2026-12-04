package com.xjy.gateway.filter;

import com.xjy.trace.TraceContext;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * traceId 全局过滤器：透传或生成 traceId，注入下游请求头并回写响应头。
 * Implements: plan.md#4.3 可观测性（仅 traceId）；plan.md#1.4 AD-02。
 */
@Component
public class TraceIdGlobalFilter implements GlobalFilter, Ordered {

    public static final String TRACE_ID_EXCHANGE_ATTR = "com.xjy.gateway.traceId";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String incomingTraceId = exchange.getRequest().getHeaders().getFirst(TraceContext.HEADER_NAME);
        String traceId = (incomingTraceId == null || incomingTraceId.isBlank())
                ? TraceContext.generateTraceId()
                : incomingTraceId;
        exchange.getAttributes().put(TRACE_ID_EXCHANGE_ATTR, traceId);
        exchange.getResponse().getHeaders().set(TraceContext.HEADER_NAME, traceId);
        ServerWebExchange mutatedExchange = exchange.mutate()
                .request(builder -> builder.headers(headers -> headers.set(TraceContext.HEADER_NAME, traceId)))
                .build();
        return chain.filter(mutatedExchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
