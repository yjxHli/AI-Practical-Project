package com.xjy.data.config;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * 导入链路阈值配置（启动期校验，非法值拒绝启动）。
 * Implements: plan.md#4.2 配置与环境；spec.md#NFR-07（3GB）、NFR-09（500MB 分批）、NFR-11（串行）。
 */
@ConfigurationProperties(prefix = "import")
public class ImportProperties {

    private static final long MAX_FILE_SIZE_BYTES = DataSize.ofGigabytes(3).toBytes();

    private DataSize maxFileSize = DataSize.ofGigabytes(3);
    /** 超过该阈值改为异步分批解析，避免同步解析大文件占满内存。 */
    private DataSize largeFileThreshold = DataSize.ofMegabytes(50);
    private DataSize batchSize = DataSize.ofMegabytes(500);
    private Duration pendingTimeout = Duration.ofMinutes(30);
    private Duration serialLockTtl = Duration.ofMinutes(30);
    private Duration mappingCacheTtl = Duration.ofDays(30);

    @PostConstruct
    void validate() {
        requirePositive(maxFileSize.toBytes(), "import.max-file-size");
        if (maxFileSize.toBytes() > MAX_FILE_SIZE_BYTES) {
            throw new IllegalStateException(
                    "import.max-file-size 不得超过 3GB，当前=" + maxFileSize);
        }
        requirePositive(largeFileThreshold.toBytes(), "import.large-file-threshold");
        if (largeFileThreshold.toBytes() > maxFileSize.toBytes()) {
            throw new IllegalStateException(
                    "import.large-file-threshold 不得大于 import.max-file-size，当前="
                            + largeFileThreshold);
        }
        requirePositive(batchSize.toBytes(), "import.batch-size");
        if (batchSize.toBytes() > maxFileSize.toBytes()) {
            throw new IllegalStateException(
                    "import.batch-size 不得大于 import.max-file-size，当前=" + batchSize);
        }
        requirePositive(pendingTimeout, "import.pending-timeout");
        requirePositive(serialLockTtl, "import.serial-lock-ttl");
        requirePositive(mappingCacheTtl, "import.mapping-cache-ttl");
    }

    private static void requirePositive(long value, String propertyName) {
        if (value <= 0) {
            throw new IllegalStateException(propertyName + " 必须为正数，当前=" + value);
        }
    }

    private static void requirePositive(Duration value, String propertyName) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalStateException(propertyName + " 必须为正数，当前=" + value);
        }
    }

    public DataSize getMaxFileSize() {
        return maxFileSize;
    }

    public void setMaxFileSize(DataSize maxFileSize) {
        this.maxFileSize = maxFileSize;
    }

    public DataSize getLargeFileThreshold() {
        return largeFileThreshold;
    }

    public void setLargeFileThreshold(DataSize largeFileThreshold) {
        this.largeFileThreshold = largeFileThreshold;
    }

    public DataSize getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(DataSize batchSize) {
        this.batchSize = batchSize;
    }

    public Duration getPendingTimeout() {
        return pendingTimeout;
    }

    public void setPendingTimeout(Duration pendingTimeout) {
        this.pendingTimeout = pendingTimeout;
    }

    public Duration getSerialLockTtl() {
        return serialLockTtl;
    }

    public void setSerialLockTtl(Duration serialLockTtl) {
        this.serialLockTtl = serialLockTtl;
    }

    public Duration getMappingCacheTtl() {
        return mappingCacheTtl;
    }

    public void setMappingCacheTtl(Duration mappingCacheTtl) {
        this.mappingCacheTtl = mappingCacheTtl;
    }
}
