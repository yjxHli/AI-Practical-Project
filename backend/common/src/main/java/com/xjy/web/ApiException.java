package com.xjy.web;

/**
 * 可预期业务失败异常：语义化错误码 + 面向用户的提示信息。
 * Implements: plan.md#4.1 防御性策略（业务规则冲突 → Result 语义化 code）。
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;

    public ApiException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public ApiException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
