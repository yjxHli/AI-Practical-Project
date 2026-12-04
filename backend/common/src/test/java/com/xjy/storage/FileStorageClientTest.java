package com.xjy.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 本地磁盘文件存储客户端测试（T016）：分片上传/合并/删除/过期清理与失败显式。
 * Implements: plan.md#1.4 AD-07（本地磁盘裁决）；spec.md#NFR-07、NFR-08。
 */
class FileStorageClientTest {

    @TempDir
    Path tempDir;

    @Test
    void chunkUpload_thenMergeAndDelete() throws IOException {
        FileStorageClient client = new LocalDiskFileStorageClient(tempDir, Duration.ofHours(24));

        client.createUpload("up-1", "jobs.xlsx");
        client.saveChunk("up-1", 2, "CCC".getBytes(StandardCharsets.UTF_8));
        client.saveChunk("up-1", 0, "AAA".getBytes(StandardCharsets.UTF_8));
        client.saveChunk("up-1", 1, "BBB".getBytes(StandardCharsets.UTF_8));

        assertThat(client.uploadedChunks("up-1")).containsExactly(0, 1, 2);

        Path merged = client.mergeChunks("up-1", "jobs.xlsx");
        assertThat(Files.readString(merged, StandardCharsets.UTF_8)).isEqualTo("AAABBBCCC");

        client.deleteUpload("up-1");
        assertThat(client.uploadedChunks("up-1")).isEmpty();

        client.deleteFile(merged);
        assertThat(Files.exists(merged)).isFalse();
    }

    @Test
    void mergeWithMissingChunk_failsExplicitly() {
        FileStorageClient client = new LocalDiskFileStorageClient(tempDir, Duration.ofHours(24));
        client.createUpload("up-2", "jobs.csv");
        client.saveChunk("up-2", 0, "A".getBytes(StandardCharsets.UTF_8));
        client.saveChunk("up-2", 2, "C".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> client.mergeChunks("up-2", "jobs.csv"))
                .isInstanceOf(FileStorageException.class)
                .hasMessageContaining("up-2");
    }

    @Test
    void mergeUnknownUpload_failsExplicitly() {
        FileStorageClient client = new LocalDiskFileStorageClient(tempDir, Duration.ofHours(24));

        assertThatThrownBy(() -> client.mergeChunks("not-exists", "jobs.csv"))
                .isInstanceOf(FileStorageException.class)
                .hasMessageContaining("not-exists");
    }

    @Test
    void cleanupExpiredUploads_removesOnlyExpiredUploads() throws IOException {
        FileStorageClient client = new LocalDiskFileStorageClient(tempDir, Duration.ofMinutes(30));
        client.createUpload("expired", "old.csv");
        client.createUpload("fresh", "new.csv");
        client.saveChunk("fresh", 0, "F".getBytes(StandardCharsets.UTF_8));

        Path expiredDir = tempDir.resolve("uploads").resolve("expired");
        Files.setLastModifiedTime(expiredDir,
                FileTime.fromMillis(System.currentTimeMillis() - Duration.ofHours(2).toMillis()));

        int removed = client.cleanupExpiredUploads();

        assertThat(removed).isEqualTo(1);
        assertThat(client.uploadedChunks("expired")).isEmpty();
        assertThat(client.uploadedChunks("fresh")).containsExactly(0);
    }
}
