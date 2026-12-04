package com.xjy.ai.client;

/**
 * 模型 HTTP 调用失败：携带可辨识错误码与诊断上下文（模型/耗时/请求摘要），
 * 供打标消费者落 ai_call_log 并显式暴露（可重试，不产出不完整结果）。
 * Implements: spec.md#REQ-10、AC-12、AC-84、INV-07；plan.md#4.1。
 */
public class ModelCallException extends RuntimeException {

    public static final String CODE_NOT_APPLIED = "MODEL_NOT_APPLIED";
    public static final String CODE_TIMEOUT = "MODEL_TIMEOUT";
    public static final String CODE_UNAVAILABLE = "MODEL_UNAVAILABLE";
    public static final String CODE_INVALID_RESPONSE = "MODEL_INVALID_RESPONSE";

    private final String errorCode;

    public ModelCallException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ModelCallException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
