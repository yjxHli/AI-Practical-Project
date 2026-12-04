package com.xjy.data;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * data-service 启动类（data_db）。
 * Implements: plan.md#2.3 服务内传统 MVC 分层；#3.2 内部 OpenFeign 调用；AD-13 ES 只读索引
 */
@SpringBootApplication(scanBasePackages = "com.xjy")
@EnableFeignClients(basePackages = "com.xjy.data.client")
@EnableScheduling
public class DataServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(DataServiceApplication.class, args);
    }
}
