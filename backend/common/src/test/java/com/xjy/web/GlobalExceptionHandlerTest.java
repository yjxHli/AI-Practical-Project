package com.xjy.web;

import com.xjy.trace.TraceContext;
import com.xjy.trace.TraceIdFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 统一响应与全局异常处理契约测试（T003）。
 * Implements: plan.md#3.2 统一响应与状态码策略；plan.md#4.1 Fail-Fast；spec.md#INV-07。
 * （基础设施守护类，无直接 AC）
 */
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new TraceIdFilter())
                .build();
    }

    @Test
    void result_serializesCodeMessageDataTraceId() throws Exception {
        mockMvc.perform(get("/probe/success"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(Result.SUCCESS_CODE))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.data").value("payload"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @ParameterizedTest(name = "{0} -> HTTP {1}")
    @MethodSource("httpStatusMappings")
    void apiException_mapsToHttpStatusAndSemanticCode(ErrorCode errorCode, int expectedStatus)
            throws Exception {
        mockMvc.perform(get("/probe/fail").param("code", errorCode.name()))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.code").value(errorCode.getCode()))
                .andExpect(jsonPath("$.message").value(errorCode.getMessage()))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    private static Stream<Arguments> httpStatusMappings() {
        return Stream.of(
                Arguments.of(ErrorCode.PARAM_INVALID, 400),
                Arguments.of(ErrorCode.UNAUTHORIZED, 401),
                Arguments.of(ErrorCode.FORBIDDEN, 403),
                Arguments.of(ErrorCode.NOT_FOUND, 404),
                Arguments.of(ErrorCode.CONFLICT, 409),
                Arguments.of(ErrorCode.PAYLOAD_TOO_LARGE, 413),
                Arguments.of(ErrorCode.TOO_MANY_REQUESTS, 429),
                Arguments.of(ErrorCode.INTERNAL_ERROR, 500),
                Arguments.of(ErrorCode.SERVICE_UNAVAILABLE, 503));
    }

    @Test
    void unexpectedException_returns500WithTraceIdAndNoStackTrace() throws Exception {
        mockMvc.perform(get("/probe/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(ErrorCode.INTERNAL_ERROR.getCode()))
                .andExpect(jsonPath("$.message").value(ErrorCode.INTERNAL_ERROR.getMessage()))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(content().string(not(containsString("IllegalStateException"))))
                .andExpect(content().string(not(containsString("at com.xjy"))));
    }

    @Test
    void traceId_propagatedFromIncomingHeader_andEchoedToResponseAndBody() throws Exception {
        mockMvc.perform(get("/probe/success").header(TraceContext.HEADER_NAME, "trace-abc-123"))
                .andExpect(status().isOk())
                .andExpect(header().string(TraceContext.HEADER_NAME, "trace-abc-123"))
                .andExpect(jsonPath("$.traceId").value("trace-abc-123"));
    }

    @Test
    void traceId_generatedWhenHeaderAbsent() throws Exception {
        mockMvc.perform(get("/probe/success"))
                .andExpect(status().isOk())
                .andExpect(header().exists(TraceContext.HEADER_NAME))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    /**
     * 客户端请求形态错误（请求体不可解析、方法不支持、缺参、类型不符）属参数问题，
     * 必须按 plan.md#3.2 返回 400 语义化错误码，不得被兜底成 500「系统繁忙」。
     */
    @Test
    void unreadableBody_returns400ParamInvalidInsteadOfInternalError() throws Exception {
        mockMvc.perform(post("/probe/echo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-a-json}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_INVALID.getCode()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(content().string(not(containsString(ErrorCode.INTERNAL_ERROR.getMessage()))));
    }

    @Test
    void unsupportedMethod_returns400ParamInvalidInsteadOfInternalError() throws Exception {
        mockMvc.perform(post("/probe/success"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_INVALID.getCode()))
                .andExpect(jsonPath("$.message").value(containsString("请求方法不支持")))
                .andExpect(content().string(not(containsString(ErrorCode.INTERNAL_ERROR.getMessage()))));
    }

    @Test
    void missingRequestParameter_returns400ParamInvalidInsteadOfInternalError() throws Exception {
        mockMvc.perform(get("/probe/required"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_INVALID.getCode()))
                .andExpect(jsonPath("$.message").value(containsString("name")))
                .andExpect(content().string(not(containsString(ErrorCode.INTERNAL_ERROR.getMessage()))));
    }

    @Test
    void typeMismatchParameter_returns400ParamInvalidInsteadOfInternalError() throws Exception {
        mockMvc.perform(get("/probe/typed").param("age", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_INVALID.getCode()))
                .andExpect(jsonPath("$.message").value(containsString("age")))
                .andExpect(content().string(not(containsString(ErrorCode.INTERNAL_ERROR.getMessage()))));
    }

    /**
     * 测试探针控制器：仅用于触发成功响应与各类异常，不属于业务代码。
     */
    @RestController
    static class ProbeController {

        @GetMapping("/probe/success")
        Result<String> success() {
            return Result.success("payload");
        }

        @GetMapping("/probe/fail")
        Result<Void> fail(@RequestParam("code") String code) {
            throw new ApiException(ErrorCode.valueOf(code));
        }

        @GetMapping("/probe/boom")
        Result<Void> boom() {
            throw new IllegalStateException("数据库连接失败 at com.xjy.internal.Secret");
        }

        @PostMapping("/probe/echo")
        Result<Map<String, String>> echo(@RequestBody Map<String, String> body) {
            return Result.success(body);
        }

        @GetMapping("/probe/required")
        Result<String> required(@RequestParam("name") String name) {
            return Result.success(name);
        }

        @GetMapping("/probe/typed")
        Result<Integer> typed(@RequestParam("age") int age) {
            return Result.success(age);
        }
    }
}
