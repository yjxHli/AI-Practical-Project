package com.xjy.data.config;

import com.xjy.storage.FileStorageClient;
import com.xjy.storage.LocalDiskFileStorageClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;
import java.time.Duration;

/**
 * 本地磁盘文件存储装配（AD-07）。
 * Implements: plan.md#1.4 AD-07、#4.2 配置与环境；spec.md#NFR-07、NFR-08。
 */
@Configuration
public class FileStorageConfig {

    @Bean
    public FileStorageClient fileStorageClient(
            @Value("${file.storage.root:./data/storage}") String rootDir,
            @Value("${file.storage.upload-retention-hours:24}") long uploadRetentionHours) {
        return new LocalDiskFileStorageClient(Path.of(rootDir), Duration.ofHours(uploadRetentionHours));
    }
}
