package com.xjy.web;

import com.xjy.trace.TraceContext;

/**
 * 统一响应体：{@code {code, message, data, traceId}}。
 * Implements: plan.md#3.2 统一响应与状态码策略（code="0" 成功，业务失败为语义化错误码）。
 *
 * @param <T> 业务数据类型
 */
public class Result<T> {

    public static final String SUCCESS_CODE = ErrorCode.SUCCESS.getCode();

    private String code;
    private String message;
    private T data;
    private String traceId;

    private Result() {
    }

    public static <T> Result<T> success(T data) {
        Result<T> result = new Result<>();
        result.code = ErrorCode.SUCCESS.getCode();
        result.message = ErrorCode.SUCCESS.getMessage();
        result.data = data;
        result.traceId = TraceContext.currentTraceId();
        return result;
    }

    public static Result<Void> failure(ErrorCode errorCode) {
        return failure(errorCode, errorCode.getMessage());
    }

    public static Result<Void> failure(ErrorCode errorCode, String message) {
        return failure(errorCode, message, TraceContext.currentTraceId());
    }

    /**
     * 显式指定 traceId 的失败响应（供网关等非 Servlet 线程上下文复用统一响应格式）。
     */
    public static Result<Void> failure(ErrorCode errorCode, String message, String traceId) {
        Result<Void> result = new Result<>();
        result.code = errorCode.getCode();
        result.message = message;
        result.traceId = traceId;
        return result;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }

    public String getTraceId() {
        return traceId;
    }
}
