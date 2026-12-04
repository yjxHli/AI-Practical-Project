package com.xjy.web;

import com.xjy.trace.TraceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 全局异常处理器：业务失败 → 语义化 code + 对应 HTTP 状态；请求形态错误 → 400；系统故障 → 500 + traceId，响应不泄露堆栈。
 * Implements: plan.md#3.2 统一响应与状态码策略；plan.md#4.1 Fail-Fast；spec.md#INV-07。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Result<Void>> handleApiException(ApiException ex) {
        ErrorCode errorCode = ex.getErrorCode();
        log.warn("业务异常 code={}, message={}, traceId={}",
                errorCode.getCode(), ex.getMessage(), TraceContext.currentTraceId());
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(Result.failure(errorCode, ex.getMessage()));
    }

    /** 请求体缺失或不可解析（如非法 JSON）：属客户端参数问题，不得归一为系统故障。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<Void>> handleUnreadableBody(HttpMessageNotReadableException ex) {
        return paramInvalid("请求体格式不正确，请检查后重试");
    }

    /** 请求方法不被接口支持。契约未定义 405，按客户端错误归入 400。 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return paramInvalid("请求方法不支持：" + ex.getMethod());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Result<Void>> handleMissingParameter(MissingServletRequestParameterException ex) {
        return paramInvalid("缺少必填参数：" + ex.getParameterName());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Result<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return paramInvalid("参数格式不正确：" + ex.getName());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleUnexpectedException(Exception ex) {
        log.error("系统异常 traceId={}", TraceContext.currentTraceId(), ex);
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.getHttpStatus())
                .body(Result.failure(ErrorCode.INTERNAL_ERROR));
    }

    private ResponseEntity<Result<Void>> paramInvalid(String message) {
        log.warn("请求参数异常 message={}, traceId={}", message, TraceContext.currentTraceId());
        return ResponseEntity.status(ErrorCode.PARAM_INVALID.getHttpStatus())
                .body(Result.failure(ErrorCode.PARAM_INVALID, message));
    }
}
