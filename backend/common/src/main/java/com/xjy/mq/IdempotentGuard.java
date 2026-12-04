package com.xjy.mq;

/**
 * 消费幂等守卫：同一业务键仅允许首次标记成功。
 * Implements: plan.md#1.4 AD-04、plan.md#4.1 UH-18；spec.md#AC-57。
 */
@FunctionalInterface
public interface IdempotentGuard {

    /**
     * @return true 表示首次处理；false 表示重复投递
     */
    boolean tryMarkProcessed(String dedupKey);

    /**
     * 释放业务键标记：人工重试时允许同一业务键重新处理（默认空实现，兼容无状态守卫）。
     */
    default void release(String dedupKey) {
    }
}
