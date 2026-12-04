package com.xjy.curriculum.config;

import com.xjy.storage.FileStorageClient;
import com.xjy.storage.LocalDiskFileStorageClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;
import java.time.Duration;

/**
 * 本地磁盘文件存储装配（AD-07）：课程附件文件本体落盘。
 * Implements: plan.md#1.4 AD-07、#4.2 配置与环境；spec.md#REQ-27、NFR-07。
 */
@Configuration
public class FileStorageConfig {

    @Bean
    public FileStorageClient fileStorageClient(
            @Value("${file.storage.root:./data/curriculum-storage}") String rootDir,
            @Value("${file.storage.upload-retention-hours:24}") long uploadRetentionHours) {
        return new LocalDiskFileStorageClient(Path.of(rootDir),
                Duration.ofHours(uploadRetentionHours));
    }
}
