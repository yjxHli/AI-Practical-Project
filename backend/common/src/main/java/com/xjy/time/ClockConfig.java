package com.xjy.time;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * 时间源装配：业务服务统一注入 Clock，保证同比环比/超时清理等逻辑可测。
 * 采用系统默认时区（部署为 Asia/Shanghai），避免 LocalDateTime 写入数据库时出现 UTC 与本地时间混用。
 * Implements: plan.md#2.4 关键抽象（Clock）；plan.md#1.4 AD-05。
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
