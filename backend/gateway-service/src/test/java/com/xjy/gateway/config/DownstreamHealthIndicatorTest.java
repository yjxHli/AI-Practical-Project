package com.xjy.gateway.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T262：网关聚合下游健康测试（基础设施守护类，无直接 AC）。
 * 四个下游服务实例均存在→UP；部分缺失→网关保持 UP 且 downstreamStatus=DEGRADED；服务发现未启用→UNKNOWN。
 * Implements: plan.md#4.3 可观测性、T262。
 */
@DisplayName("DownstreamHealthIndicator 网关聚合下游健康（T262）")
class DownstreamHealthIndicatorTest {

    private static ServiceInstance instance(String service) {
        return new DefaultServiceInstance(service + "-1", service, "localhost", 8081, false);
    }

    @Test
    @DisplayName("四个下游均有实例：聚合状态 UP 并列出各服务实例数")
    void allDownstreamUp() {
        DiscoveryClient client = mock(DiscoveryClient.class);
        for (String service : DownstreamHealthIndicator.DOWNSTREAM_SERVICES) {
            when(client.getInstances(service)).thenReturn(List.of(instance(service)));
        }

        Health health = new DownstreamHealthIndicator(client).health().block();

        assertThat(health).isNotNull();
        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("downstreamStatus", "UP")
                .containsKeys("user-service", "ai-service", "data-service", "curriculum-service");
    }

    @Test
    @DisplayName("部分下游无实例：网关健康保持 UP，downstreamStatus=DEGRADED 并保留各服务实例数")
    void partialDownstreamDegraded() {
        DiscoveryClient client = mock(DiscoveryClient.class);
        when(client.getInstances("user-service")).thenReturn(List.of(instance("user-service")));
        when(client.getInstances("ai-service")).thenReturn(List.of());
        when(client.getInstances("data-service")).thenReturn(List.of(instance("data-service")));
        when(client.getInstances("curriculum-service")).thenReturn(List.of());

        Health health = new DownstreamHealthIndicator(client).health().block();

        assertThat(health).isNotNull();
        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("downstreamStatus", "DEGRADED")
                .containsEntry("ai-service", 0)
                .containsEntry("curriculum-service", 0);
    }

    @Test
    @DisplayName("服务发现未启用（全部无实例）：返回 UNKNOWN，不把网关自身判为 DOWN")
    void discoveryDisabledUnknown() {
        DiscoveryClient client = mock(DiscoveryClient.class);
        when(client.getInstances(org.mockito.ArgumentMatchers.anyString())).thenReturn(List.of());

        Health health = new DownstreamHealthIndicator(client).health().block();

        assertThat(health).isNotNull();
        assertThat(health.getStatus()).isEqualTo(Status.UNKNOWN);
        assertThat(health.getDetails()).containsKey("reason");
    }
}
