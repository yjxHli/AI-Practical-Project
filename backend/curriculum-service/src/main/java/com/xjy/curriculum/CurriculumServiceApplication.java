package com.xjy.curriculum;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * curriculum-service 启动类（curriculum_db）。
 * Implements: plan.md#2.3 服务内传统 MVC 分层
 */
@SpringBootApplication(scanBasePackages = "com.xjy")
@EnableFeignClients(basePackages = "com.xjy.curriculum.client")
public class CurriculumServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CurriculumServiceApplication.class, args);
    }
}
