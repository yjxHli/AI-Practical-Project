package com.xjy.user.auth;

import com.xjy.auth.AuthPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * JWT 签发与黑名单写入机制测试（T007）。
 * Implements: spec.md#REQ-01/REQ-02、AC-01、AC-65；plan.md#1.4 AD-11。
 */
class JwtServiceTest {

    private static final String SECRET = "user-service-test-secret-0123456789abcdef-0123456789";
    private static final AuthPrincipal PRINCIPAL = new AuthPrincipal(1L, "zhangsan",
            List.of("系统管理员"), List.of("账号管理", "参数配置"), "全系统", "jti-001");

    private final TokenBlacklist blacklist = mock(TokenBlacklist.class);
    private final JwtService jwtService =
            new JwtService(SECRET, Duration.ofHours(2), Duration.ofDays(7), blacklist);

    @Test
    void ac01_issueToken_containsRolePermissionDataScopeClaims() {
        String token = jwtService.issue(PRINCIPAL, false);

        AuthPrincipal parsed = jwtService.parse(token);

        assertThat(parsed.getUserId()).isEqualTo(1L);
        assertThat(parsed.getAccountName()).isEqualTo("zhangsan");
        assertThat(parsed.getRoles()).containsExactly("系统管理员");
        assertThat(parsed.getPermPoints()).containsExactly("账号管理", "参数配置");
        assertThat(parsed.getDataScope()).isEqualTo("全系统");
        assertThat(parsed.getTokenId()).isEqualTo("jti-001");
    }

    @Test
    void rememberMe_issuesLongerLivedToken() {
        Duration normalTtl = ttlOf(jwtService.issue(PRINCIPAL, false));
        Duration rememberMeTtl = ttlOf(jwtService.issue(PRINCIPAL, true));

        assertThat(normalTtl).isEqualTo(Duration.ofHours(2));
        assertThat(rememberMeTtl).isEqualTo(Duration.ofDays(7));
    }

    @Test
    void tamperedToken_parseFails() {
        String token = jwtService.issue(PRINCIPAL, false);
        String tampered = token.substring(0, token.length() - 1)
                + (token.endsWith("A") ? "B" : "A");

        assertThatThrownBy(() -> jwtService.parse(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredToken_parseFails() {
        JwtService expiredIssuer =
                new JwtService(SECRET, Duration.ofMinutes(-1), Duration.ofMinutes(-1), blacklist);
        String expiredToken = expiredIssuer.issue(PRINCIPAL, false);

        assertThatThrownBy(() -> jwtService.parse(expiredToken)).isInstanceOf(JwtException.class);
    }

    @Test
    void ac65_revokeToken_writesTokenIdToBlacklist() {
        String token = jwtService.issue(PRINCIPAL, false);

        jwtService.revoke(token);

        verify(blacklist).revoke(eq("jti-001"), any(Duration.class));
    }

    @Test
    void blankSecret_failsFast() {
        assertThatThrownBy(() -> new JwtService(" ", Duration.ofHours(2), Duration.ofDays(7), blacklist))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Duration ttlOf(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return Duration.ofMillis(claims.getExpiration().getTime() - claims.getIssuedAt().getTime());
    }
}
