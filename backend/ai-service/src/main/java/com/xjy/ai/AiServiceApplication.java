package com.xjy.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * ai-service 启动类（ai_db）。
 * Implements: plan.md#2.3 服务内传统 MVC 分层
 */
@SpringBootApplication(scanBasePackages = "com.xjy")
@EnableFeignClients(basePackages = "com.xjy.ai.client")
public class AiServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiServiceApplication.class, args);
    }
}
