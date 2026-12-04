package com.xjy.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 网关路由表：四组前缀与 plan.md#3.2 一一对应；上传路径单独成路由并标记限流豁免。
 * Implements: plan.md#3.2 网关路由与横切策略；plan.md#1.4 AD-02。
 */
@Configuration
public class RouteConfig {

    public static final String META_RATE_LIMIT_EXEMPT = "rate-limit-exempt";

    @Bean
    public RouteLocator gatewayRouteLocator(
            RouteLocatorBuilder builder,
            @Value("${gateway.routes.user-service-uri:http://localhost:8081}") String userServiceUri,
            @Value("${gateway.routes.ai-service-uri:http://localhost:8082}") String aiServiceUri,
            @Value("${gateway.routes.data-service-uri:http://localhost:8083}") String dataServiceUri,
            @Value("${gateway.routes.curriculum-service-uri:http://localhost:8084}") String curriculumServiceUri) {
        return builder.routes()
                .route("user-service", route -> route
                        .path("/api/v1/auth/**",
                                "/api/v1/admin/accounts/**",
                                "/api/v1/admin/approvals/**",
                                "/api/v1/admin/params/**",
                                "/api/v1/admin/permission-matrix",
                                "/api/v1/audit/**")
                        .uri(userServiceUri))
                .route("ai-service", route -> route
                        .path("/api/v1/admin/models/**")
                        .uri(aiServiceUri))
                .route("data-service-imports-upload", route -> route
                        .path("/api/v1/imports/upload/**")
                        .metadata(META_RATE_LIMIT_EXEMPT, true)
                        .uri(dataServiceUri))
                .route("data-service", route -> route
                        .path("/api/v1/imports/**",
                                "/api/v1/data/**",
                                "/api/v1/dashboard/**",
                                "/api/v1/analysis/**",
                                "/api/v1/suggestions/**",
                                "/api/v1/reports/**",
                                "/api/v1/achievements",
                                "/api/v1/skill-tags/**",
                                "/api/v1/brand/**",
                                "/api/v1/records/**",
                                "/api/v1/collect-tasks/**",
                                "/api/v1/quality/**",
                                "/api/v1/global/**")
                        .uri(dataServiceUri))
                .route("curriculum-service", route -> route
                        .path("/api/v1/course-systems/**",
                                "/api/v1/courses/**",
                                "/api/v1/skill-points/**",
                                "/api/v1/course-updates/**")
                        .uri(curriculumServiceUri))
                .build();
    }
}
