package com.xjy.gateway.support;

import com.xjy.auth.AuthPrincipal;
import com.xjy.auth.JwtCodec;

import java.time.Duration;
import java.util.List;

/**
 * 测试用 JWT 常量与签发工具（测试专用）。
 */
public final class AuthTestTokens {

    public static final String SECRET = "gateway-test-secret-0123456789abcdef-0123456789";
    public static final long USER_ID = 7L;
    public static final String DATA_SCOPE = "全校产业/专业数据";

    private static final JwtCodec CODEC = new JwtCodec(SECRET, Duration.ofHours(2), Duration.ofDays(7));
    private static final AuthPrincipal PRINCIPAL = new AuthPrincipal(USER_ID, "analyst",
            List.of("数据分析员"), List.of("数据导入", "标签维护"), DATA_SCOPE, "jti-gateway-test");

    private AuthTestTokens() {
    }

    public static AuthPrincipal principal() {
        return PRINCIPAL;
    }

    public static String bearer() {
        return "Bearer " + CODEC.issue(PRINCIPAL, false);
    }
}
