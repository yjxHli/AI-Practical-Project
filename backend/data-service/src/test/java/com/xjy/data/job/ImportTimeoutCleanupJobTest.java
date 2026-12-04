package com.xjy.data.job;

import com.xjy.data.config.ImportProperties;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.storage.LocalDiskFileStorageClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T068：导入"待处理"超时清理 Job 测试（29/30/31 分钟边界、已处理不受影响、临时文件同步删除）。
 * Implements: spec.md#REQ-04、OPEN-05（30 分钟）；plan.md#1.2 UH-03、#4.4 定时任务 ①。
 */
class ImportTimeoutCleanupJobTest {

    @TempDir
    Path tempDir;

    private final ImportTaskMapper mapper = mock(ImportTaskMapper.class);
    private ImportTimeoutCleanupJob job;
    private LocalDateTime now;
    private Path expiredFile;

    @BeforeEach
    void setUp() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
        now = LocalDateTime.now(clock);
        expiredFile = tempDir.resolve("files").resolve("jobs.csv");
        Files.createDirectories(expiredFile.getParent());
        Files.writeString(expiredFile, "stated-content");
        job = new ImportTimeoutCleanupJob(mapper,
                new LocalDiskFileStorageClient(tempDir, Duration.ofHours(1)),
                new ImportProperties(), clock);
    }

    @Test
    @DisplayName("UH-03 待处理超时边界：29/30 分钟保留，31 分钟删除并同步清理临时记录与磁盘文件")
    void uh03_pendingTimeoutBoundary() {
        when(mapper.findPendingTasks()).thenReturn(List.of(
                new ImportTaskMapper.PendingTask(1L, "IMP-1", expiredFile.toString(),
                        now.minusMinutes(31), "PENDING"),
                new ImportTaskMapper.PendingTask(2L, "IMP-2", null,
                        now.minusMinutes(30), "PENDING"),
                new ImportTaskMapper.PendingTask(3L, "IMP-3", null,
                        now.minusMinutes(29), "PENDING")));

        int removed = job.cleanup();

        assertThat(removed).isEqualTo(1);
        assertThat(Files.exists(expiredFile)).isFalse();
        verify(mapper).deleteTempRecords(1L);
        verify(mapper).deleteTask(1L);
        verify(mapper, never()).deleteTempRecords(2L);
        verify(mapper, never()).deleteTask(2L);
        verify(mapper, never()).deleteTempRecords(3L);
        verify(mapper, never()).deleteTask(3L);
    }

    @Test
    @DisplayName("UH-03 已处理后的任务不受超时清理影响（仅待处理可被删除）")
    void uh03_processedTaskUntouched() {
        when(mapper.findPendingTasks()).thenReturn(List.of(
                new ImportTaskMapper.PendingTask(9L, "IMP-9", expiredFile.toString(),
                        now.minusMinutes(120), "PROCESSED")));

        assertThat(job.cleanup()).isZero();
        assertThat(Files.exists(expiredFile)).isTrue();
        verify(mapper, never()).deleteTempRecords(anyLong());
        verify(mapper, never()).deleteTask(anyLong());
    }

    @Test
    @DisplayName("UH-03 过期待处理任务无磁盘文件（file_object_key 为空）仍清理临时任务记录")
    void uh03_expiredTaskWithoutFile_stillCleaned() {
        when(mapper.findPendingTasks()).thenReturn(List.of(
                new ImportTaskMapper.PendingTask(5L, "IMP-5", null, now.minusMinutes(45), "PENDING")));

        assertThat(job.cleanup()).isEqualTo(1);
        verify(mapper).deleteTempRecords(5L);
        verify(mapper).deleteTask(5L);
    }
}
