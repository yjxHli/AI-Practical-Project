package com.xjy.ai.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.xjy.ai.AiServiceApplication;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 架构守护测试（T002）：ai-service 分层边界与跨服务边界。
 * Implements: plan.md#5.1 架构守护；constitution.md §4 边界。
 * （基础设施守护类，无直接 AC）
 */
class ArchitectureTest {

    private static final JavaClasses SERVICE_CLASSES =
            new ClassFileImporter().importPackagesOf(AiServiceApplication.class);

    @Test
    void controller_shouldNotDependOnMapper() {
        noClasses().that().resideInAPackage("com.xjy.ai.controller..")
                .should().dependOnClassesThat().resideInAPackage("com.xjy.ai.mapper..")
                .check(SERVICE_CLASSES);
    }

    @Test
    void service_shouldNotDependOnWebLayer() {
        noClasses().that().resideInAPackage("com.xjy.ai.service..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("org.springframework.web..", "jakarta.servlet..")
                .check(SERVICE_CLASSES);
    }

    @Test
    void service_shouldNotDependOnOtherServiceDomains() {
        noClasses().that().resideInAPackage("com.xjy.ai..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.xjy.gateway..", "com.xjy.user..", "com.xjy.data..",
                        "com.xjy.curriculum..")
                .check(SERVICE_CLASSES);
    }
}
