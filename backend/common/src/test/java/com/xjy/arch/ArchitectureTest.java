package com.xjy.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 架构守护测试（T002）：common 无业务模型——公共件不得反向依赖任何业务服务域。
 * Implements: plan.md#5.1 架构守护；plan.md#2.3 common 边界；constitution.md §4。
 * （基础设施守护类，无直接 AC）
 */
class ArchitectureTest {

    private static final JavaClasses COMMON_CLASSES = new ClassFileImporter().importPackages("com.xjy");

    @Test
    void commonPackages_shouldNotDependOnBusinessServiceDomains() {
        noClasses().that().resideInAnyPackage("com.xjy.web..", "com.xjy.trace..", "com.xjy.auth..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.xjy.gateway..", "com.xjy.user..", "com.xjy.ai..",
                        "com.xjy.data..", "com.xjy.curriculum..")
                .check(COMMON_CLASSES);
    }
}
