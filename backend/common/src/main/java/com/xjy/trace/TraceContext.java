package com.xjy.trace;

import org.slf4j.MDC;

import java.util.UUID;

/**
 * traceId 上下文：请求级传递 traceId（MDC），用于日志诊断与响应回显。
 * Implements: plan.md#4.3 可观测性（链路追踪仅 traceId）；spec.md#INV-07。
 */
public final class TraceContext {

    public static final String HEADER_NAME = "X-Trace-Id";
    public static final String MDC_KEY = "traceId";

    private TraceContext() {
    }

    public static void set(String traceId) {
        MDC.put(MDC_KEY, traceId);
    }

    public static String currentTraceId() {
        return MDC.get(MDC_KEY);
    }

    public static void clear() {
        MDC.remove(MDC_KEY);
    }

    public static String generateTraceId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
