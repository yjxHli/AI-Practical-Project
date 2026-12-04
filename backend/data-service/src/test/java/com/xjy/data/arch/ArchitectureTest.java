package com.xjy.data.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.xjy.data.DataServiceApplication;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 架构守护测试（T002）：data-service 分层边界与跨服务边界。
 * Implements: plan.md#5.1 架构守护；constitution.md §4 边界。
 * （基础设施守护类，无直接 AC）
 */
class ArchitectureTest {

    /**
     * 仅对生产代码做分层守护：测试类可合法 mock Mapper，不纳入包依赖规则。
     */
    private static final JavaClasses SERVICE_CLASSES =
            new ClassFileImporter()
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .importPackagesOf(DataServiceApplication.class);

    @Test
    void controller_shouldNotDependOnMapper() {
        noClasses().that().resideInAPackage("com.xjy.data.controller..")
                .should().dependOnClassesThat().resideInAPackage("com.xjy.data.mapper..")
                .check(SERVICE_CLASSES);
    }

    @Test
    void service_shouldNotDependOnWebLayer() {
        noClasses().that().resideInAPackage("com.xjy.data.service..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("org.springframework.web..", "jakarta.servlet..")
                .check(SERVICE_CLASSES);
    }

    @Test
    void service_shouldNotDependOnOtherServiceDomains() {
        noClasses().that().resideInAPackage("com.xjy.data..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.xjy.gateway..", "com.xjy.user..", "com.xjy.ai..",
                        "com.xjy.curriculum..")
                .check(SERVICE_CLASSES);
    }
}
