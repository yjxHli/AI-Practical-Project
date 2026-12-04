package com.xjy.gateway.config;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.ReactiveHealthIndicator;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 网关聚合下游健康：基于服务发现实例数判断 user/ai/data/curriculum 四个下游是否可用。
 * 网关自身健康状态保持 UP（避免下游缺失导致网关被编排器反复重启），通过 downstreamStatus 与各服务实例数暴露降级；
 * 服务发现未启用或全部无实例时返回 UNKNOWN。
 * Implements: plan.md#4.3 可观测性（网关聚合下游健康）、T262。
 */
@Component
public class DownstreamHealthIndicator implements ReactiveHealthIndicator {

    static final List<String> DOWNSTREAM_SERVICES = List.of(
            "user-service", "ai-service", "data-service", "curriculum-service");

    private final DiscoveryClient discoveryClient;

    public DownstreamHealthIndicator(DiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    @Override
    public Mono<Health> health() {
        return Mono.fromCallable(this::aggregate)
                .subscribeOn(Schedulers.boundedElastic());
    }

    private Health aggregate() {
        Map<String, Integer> instances = new LinkedHashMap<>();
        for (String service : DOWNSTREAM_SERVICES) {
            instances.put(service, discoveryClient.getInstances(service).size());
        }
        if (instances.values().stream().allMatch(count -> count == 0)) {
            return Health.unknown()
                    .withDetail("reason", "服务发现未启用或下游均未注册")
                    .withDetails(instances)
                    .build();
        }
        boolean allUp = instances.values().stream().allMatch(count -> count > 0);
        return Health.up()
                .withDetail("downstreamStatus", allUp ? "UP" : "DEGRADED")
                .withDetails(instances)
                .build();
    }
}
