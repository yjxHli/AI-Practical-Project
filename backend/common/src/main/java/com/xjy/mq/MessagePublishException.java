package com.xjy.mq;

/**
 * 消息发送失败：显式暴露（INV-07），禁止静默丢弃。
 * Implements: spec.md#INV-07；plan.md#4.1。
 */
public class MessagePublishException extends RuntimeException {

    public MessagePublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
