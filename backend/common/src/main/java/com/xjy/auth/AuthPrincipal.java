package com.xjy.auth;

import java.time.Instant;
import java.util.List;

/**
 * 认证主体：JWT Claims 载体（角色/权限点/数据范围），供网关注入与业务服务消费。
 * Implements: plan.md#1.4 AD-11；spec.md#REQ-01、REQ-63。
 */
public class AuthPrincipal {

    private final long userId;
    private final String accountName;
    private final List<String> roles;
    private final List<String> permPoints;
    private final String dataScope;
    private final String tokenId;
    private final Instant issuedAt;

    public AuthPrincipal(long userId, String accountName, List<String> roles,
                         List<String> permPoints, String dataScope, String tokenId) {
        this(userId, accountName, roles, permPoints, dataScope, tokenId, null);
    }

    public AuthPrincipal(long userId, String accountName, List<String> roles,
                         List<String> permPoints, String dataScope, String tokenId, Instant issuedAt) {
        this.userId = userId;
        this.accountName = accountName;
        this.roles = roles == null ? List.of() : List.copyOf(roles);
        this.permPoints = permPoints == null ? List.of() : List.copyOf(permPoints);
        this.dataScope = dataScope;
        this.tokenId = tokenId;
        this.issuedAt = issuedAt;
    }

    public long getUserId() {
        return userId;
    }

    public String getAccountName() {
        return accountName;
    }

    public List<String> getRoles() {
        return roles;
    }

    public List<String> getPermPoints() {
        return permPoints;
    }

    public String getDataScope() {
        return dataScope;
    }

    public String getTokenId() {
        return tokenId;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }
}
