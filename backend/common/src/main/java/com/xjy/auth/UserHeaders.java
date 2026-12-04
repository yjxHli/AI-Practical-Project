package com.xjy.auth;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 网关注入的用户上下文请求头（覆盖写入，防前端伪造）。
 * HTTP 头仅安全承载 ASCII，多值文本按 URL 编码（UTF-8）写入，下游服务用 {@link #decodeValue} 还原。
 * Implements: plan.md#3.2 网关注入头；plan.md#1.4 AD-11。
 */
public final class UserHeaders {

    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLES = "X-User-Roles";
    public static final String PERM_POINTS = "X-Perm-Points";
    public static final String DATA_SCOPE = "X-Data-Scope";

    private UserHeaders() {
    }

    public static String encodeValue(String raw) {
        return raw == null ? "" : URLEncoder.encode(raw, StandardCharsets.UTF_8);
    }

    public static String decodeValue(String encoded) {
        return encoded == null ? null : URLDecoder.decode(encoded, StandardCharsets.UTF_8);
    }
}
