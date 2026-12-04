package com.xjy.gateway.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.xjy.gateway.GatewayServiceApplication;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 架构守护测试（T002）：gateway-service 不得直连任何业务服务域（跨服务仅网关/OpenFeign/MQ 三通道）。
 * Implements: plan.md#5.1 架构守护；plan.md#2.3 依赖规则；constitution.md §4。
 * （基础设施守护类，无直接 AC）
 */
class ArchitectureTest {

    private static final JavaClasses GATEWAY_CLASSES =
            new ClassFileImporter().importPackagesOf(GatewayServiceApplication.class);

    @Test
    void gateway_shouldNotDependOnBusinessServiceDomains() {
        noClasses().that().resideInAPackage("com.xjy.gateway..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.xjy.user..", "com.xjy.ai..", "com.xjy.data..",
                        "com.xjy.curriculum..")
                .check(GATEWAY_CLASSES);
    }
}
