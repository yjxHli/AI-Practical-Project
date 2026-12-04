package com.xjy.data.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 导入阈值配置启动期校验测试（T018）：非法值（0/负数/超界）拒绝启动。
 * Implements: plan.md#4.2 配置与环境；spec.md#NFR-07/09/11、INV-07。
 */
class ImportConfigValidationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ImportConfig.class);

    @Test
    void defaults_areValidAndMatchSpecThresholds() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            ImportProperties properties = context.getBean(ImportProperties.class);
            assertThat(properties.getMaxFileSize()).isEqualTo(DataSize.ofGigabytes(3));
            assertThat(properties.getBatchSize()).isEqualTo(DataSize.ofMegabytes(500));
            assertThat(properties.getPendingTimeout()).isEqualTo(Duration.ofMinutes(30));
            assertThat(properties.getSerialLockTtl()).isEqualTo(Duration.ofMinutes(30));
        });
    }

    @Test
    void zeroMaxFileSize_refusesStartup() {
        runner.withPropertyValues("import.max-file-size=0B").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("import.max-file-size");
        });
    }

    @Test
    void maxFileSizeAbove3Gb_refusesStartup() {
        runner.withPropertyValues("import.max-file-size=4GB").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("3GB");
        });
    }

    @Test
    void batchSizeAboveMaxFileSize_refusesStartup() {
        runner.withPropertyValues("import.batch-size=4GB").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("import.batch-size");
        });
    }

    @Test
    void zeroPendingTimeout_refusesStartup() {
        runner.withPropertyValues("import.pending-timeout=0s").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("import.pending-timeout");
        });
    }

    @Test
    void zeroSerialLockTtl_refusesStartup() {
        runner.withPropertyValues("import.serial-lock-ttl=0s").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("import.serial-lock-ttl");
        });
    }
}
