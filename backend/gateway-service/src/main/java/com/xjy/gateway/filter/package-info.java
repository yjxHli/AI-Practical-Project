/**
 * gateway-service 的过滤器链层：traceId 生成/透传、JWT 校验、限流、错误码归一、审计拦截。
 * Implements: plan.md#1.4 AD-02、plan.md#4.3 审计
 */
package com.xjy.gateway.filter;
