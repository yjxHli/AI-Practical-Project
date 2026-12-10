package com.xjy.data.service;

import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 大文件分批编排测试：抢占、完成落定、失败诊断与源文件缺失显式失败。
 * Implements: spec.md#NFR-09、AC-87；plan.md#1.4 AD-10、#4.4 定时任务清单。
 */
class LargeImportBatchServiceTest {

    @TempDir
    Path tempDir;

    private final ImportTaskMapper importTaskMapper = mock(ImportTaskMapper.class);
    private final ImportBatchProcessor importBatchProcessor = mock(ImportBatchProcessor.class);
    private LargeImportBatchService service;

    @BeforeEach
    void setUp() {
        service = new LargeImportBatchService(importTaskMapper, importBatchProcessor);
    }

    @Test
    @DisplayName("AC-87 扫描到待处理大文件：抢占后分批处理并落定 COMPLETED")
    void ac87_pendingTask_processedAndCompleted() throws Exception {
        Path file = tempDir.resolve("jobs.csv");
        Files.writeString(file, "公司名称,岗位名称\nA公司,Java开发\n", StandardCharsets.UTF_8);
        when(importTaskMapper.findPendingLargeTasks(10)).thenReturn(List.of(
                new ImportTaskMapper.LargeFileTask(1L, "IMP-1", "jobs.csv", file.toString(),
                        "PENDING")));
        when(importTaskMapper.claimLargeTask(1L)).thenReturn(1);

        int completed = service.processPending();

        assertThat(completed).isEqualTo(1);
        verify(importBatchProcessor).process(1L, file, "jobs.csv");
        verify(importTaskMapper).updateBatchStatus(1L, "COMPLETED", null);
    }

    @Test
    @DisplayName("AC-87 分批处理失败：任务落定 FAILED 并保留诊断信息")
    void ac87_processFailure_marksFailed() throws Exception {
        Path file = tempDir.resolve("jobs.csv");
        Files.writeString(file, "公司名称,岗位名称\nA公司,Java开发\n", StandardCharsets.UTF_8);
        when(importTaskMapper.findPendingLargeTasks(10)).thenReturn(List.of(
                new ImportTaskMapper.LargeFileTask(1L, "IMP-1", "jobs.csv", file.toString(),
                        "PENDING")));
        when(importTaskMapper.claimLargeTask(1L)).thenReturn(1);
        doThrow(new ApiException(ErrorCode.INTERNAL_ERROR, "模拟写入失败"))
                .when(importBatchProcessor).process(1L, file, "jobs.csv");

        int completed = service.processPending();

        assertThat(completed).isZero();
        verify(importTaskMapper).updateBatchStatus(eq(1L), eq("FAILED"), contains("模拟写入失败"));
    }

    @Test
    @DisplayName("AC-87 源文件不存在：显式 FAILED，不调用分批处理器")
    void ac87_missingFile_marksFailed() {
        when(importTaskMapper.findPendingLargeTasks(10)).thenReturn(List.of(
                new ImportTaskMapper.LargeFileTask(1L, "IMP-1", "jobs.csv",
                        tempDir.resolve("missing.csv").toString(), "PENDING")));
        when(importTaskMapper.claimLargeTask(1L)).thenReturn(1);

        service.processPending();

        verify(importTaskMapper).updateBatchStatus(eq(1L), eq("FAILED"),
                contains("源文件不存在"));
        verify(importBatchProcessor, never()).process(anyLong(), any(), any());
    }

    @Test
    @DisplayName("AC-87 抢占失败（并发编排）：跳过该任务")
    void ac87_claimFailed_skipped() {
        when(importTaskMapper.findPendingLargeTasks(10)).thenReturn(List.of(
                new ImportTaskMapper.LargeFileTask(1L, "IMP-1", "jobs.csv", "/tmp/jobs.csv",
                        "PENDING")));
        when(importTaskMapper.claimLargeTask(1L)).thenReturn(0);

        int completed = service.processPending();

        assertThat(completed).isZero();
        verify(importBatchProcessor, never()).process(anyLong(), any(), any());
        verify(importTaskMapper, never()).updateBatchStatus(anyLong(), any(), any());
    }
}
