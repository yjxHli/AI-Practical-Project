package com.xjy.context;

import java.util.List;

/**
 * 用户上下文：由网关注入的 JWT Claims 请求头还原（角色/权限点/数据范围）。
 * Implements: plan.md#2.4 关键抽象（UserContext）、plan.md#3.2 网关注入头。
 */
public final class UserContext {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(CurrentUser user) {
        HOLDER.set(user);
    }

    public static CurrentUser current() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }

    /**
     * 当前请求用户（来自网关覆盖写入的请求头）。
     */
    public record CurrentUser(long userId, List<String> roles, List<String> permPoints, String dataScope) {
    }
}
