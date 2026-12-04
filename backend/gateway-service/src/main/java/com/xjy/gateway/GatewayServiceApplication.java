package com.xjy.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * gateway-service 启动类（WebFlux，无库；仅扫描网关自身包，避免加载 common 中的 Servlet 组件）。
 * Implements: plan.md#1.4 AD-02、plan.md#2.3
 */
@SpringBootApplication
public class GatewayServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayServiceApplication.class, args);
    }
}
