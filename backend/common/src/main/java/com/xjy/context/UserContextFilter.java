package com.xjy.context;

import com.xjy.auth.UserHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * 用户上下文过滤器：读取网关覆盖写入的用户头，写入 {@link UserContext}，请求结束后清理。
 * Implements: plan.md#3.2 网关注入头（X-User-Id / X-User-Roles / X-Perm-Points / X-Data-Scope）；AD-11。
 */
@Component
public class UserContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String userId = request.getHeader(UserHeaders.USER_ID);
        if (userId == null || userId.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }
        UserContext.set(new UserContext.CurrentUser(
                Long.parseLong(userId.trim()),
                decodeValues(request.getHeader(UserHeaders.USER_ROLES)),
                decodeValues(request.getHeader(UserHeaders.PERM_POINTS)),
                UserHeaders.decodeValue(request.getHeader(UserHeaders.DATA_SCOPE))));
        try {
            filterChain.doFilter(request, response);
        } finally {
            UserContext.clear();
        }
    }

    private static List<String> decodeValues(String header) {
        if (header == null || header.isBlank()) {
            return List.of();
        }
        return Arrays.stream(header.split(","))
                .map(UserHeaders::decodeValue)
                .filter(value -> value != null && !value.isBlank())
                .toList();
    }
}
