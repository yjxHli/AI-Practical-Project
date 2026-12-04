package com.xjy.web;

/**
 * 语义化错误码（错误码归一基础）。
 * Implements: plan.md#3.2 统一响应与状态码策略（HTTP 400/401/403/404/409/413/429/500/503）。
 */
public enum ErrorCode {

    SUCCESS("0", 200, "操作成功"),

    PARAM_INVALID("PARAM_INVALID", 400, "请求参数不合法"),
    UNAUTHORIZED("UNAUTHORIZED", 401, "未登录或登录已失效"),
    FORBIDDEN("FORBIDDEN", 403, "无权限执行该操作"),
    NOT_FOUND("NOT_FOUND", 404, "资源不存在"),
    CONFLICT("CONFLICT", 409, "数据并发冲突，请刷新后重试"),
    PAYLOAD_TOO_LARGE("PAYLOAD_TOO_LARGE", 413, "文件超出大小限制"),
    TOO_MANY_REQUESTS("TOO_MANY_REQUESTS", 429, "请求过于频繁，请稍后重试"),
    INTERNAL_ERROR("INTERNAL_ERROR", 500, "系统繁忙，请稍后重试"),
    SERVICE_UNAVAILABLE("SERVICE_UNAVAILABLE", 503, "依赖服务暂不可用，请稍后重试");

    private final String code;
    private final int httpStatus;
    private final String message;

    ErrorCode(String code, int httpStatus, String message) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
    }

    public String getCode() {
        return code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getMessage() {
        return message;
    }
}
