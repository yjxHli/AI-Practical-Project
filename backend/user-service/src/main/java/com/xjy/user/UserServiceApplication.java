package com.xjy.user;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * user-service 启动类（user_db）。
 * Implements: plan.md#2.3 服务内传统 MVC 分层
 */
@SpringBootApplication(scanBasePackages = "com.xjy")
public class UserServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserServiceApplication.class, args);
    }
}
