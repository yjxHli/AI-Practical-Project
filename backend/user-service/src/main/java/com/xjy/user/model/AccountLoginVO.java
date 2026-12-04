package com.xjy.user.model;

import java.time.LocalDateTime;

/**
 * 账号最近登录时间项。
 * Implements: spec.md#REQ-64、AC-76。
 */
public record AccountLoginVO(Long id, String name, String accountName, LocalDateTime lastLoginAt) {
}
