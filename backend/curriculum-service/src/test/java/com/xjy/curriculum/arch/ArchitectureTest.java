package com.xjy.curriculum.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.xjy.curriculum.CurriculumServiceApplication;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 架构守护测试（T002）：curriculum-service 分层边界与跨服务边界。
 * Implements: plan.md#5.1 架构守护；constitution.md §4 边界。
 * （基础设施守护类，无直接 AC）
 */
class ArchitectureTest {

    private static final JavaClasses SERVICE_CLASSES =
            new ClassFileImporter().importPackagesOf(CurriculumServiceApplication.class);

    @Test
    void controller_shouldNotDependOnMapper() {
        noClasses().that().resideInAPackage("com.xjy.curriculum.controller..")
                .should().dependOnClassesThat().resideInAPackage("com.xjy.curriculum.mapper..")
                .check(SERVICE_CLASSES);
    }

    @Test
    void service_shouldNotDependOnWebLayer() {
        noClasses().that().resideInAPackage("com.xjy.curriculum.service..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("org.springframework.web..", "jakarta.servlet..")
                .check(SERVICE_CLASSES);
    }

    @Test
    void service_shouldNotDependOnOtherServiceDomains() {
        noClasses().that().resideInAPackage("com.xjy.curriculum..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.xjy.gateway..", "com.xjy.user..", "com.xjy.ai..",
                        "com.xjy.data..")
                .check(SERVICE_CLASSES);
    }
}
