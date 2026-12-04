package com.xjy.data.service;

import com.xjy.data.config.ImportProperties;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.ImportTempRecordEntity;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T070：大文件流式分批处理测试（分批边界、批次事务、断点续跑、进度可见）。
 * Implements: spec.md#NFR-09、AC-87；plan.md#1.4 AD-10、#2.5 事务边界。
 */
class ImportBatchProcessorTest {

    @TempDir
    Path tempDir;

    private final ImportTaskMapper mapper = mock(ImportTaskMapper.class);
    private final List<ImportTempRecordEntity> persisted = new ArrayList<>();
    private ImportProperties properties;
    private ImportBatchProcessor processor;

    @BeforeEach
    void setUp() {
        properties = new ImportProperties();
        when(mapper.maxRowNo(1L)).thenAnswer(invocation -> persisted.isEmpty() ? null
                : persisted.stream().mapToInt(ImportTempRecordEntity::getRowNo).max().getAsInt());
        when(mapper.insertTempRecords(anyList())).thenAnswer(invocation -> {
            List<ImportTempRecordEntity> records = invocation.getArgument(0);
            persisted.addAll(records);
            return records.size();
        });
        processor = new ImportBatchProcessor(mapper, new ImportFileParser(),
                new ImportBatchWriter(mapper), properties);
    }

    @Test
    @DisplayName("AC-87 超分批阈值按批次流式处理：每批独立写入并推进任务进度，不重建任务")
    void ac87_batchesFlushedPerThreshold() throws Exception {
        properties.setBatchSize(DataSize.ofBytes(1));
        Path file = writeCsv("""
                公司名称,岗位名称,工作地点,发布日期
                A公司,Java开发,南京,2026-11-01
                B公司,数据分析,杭州,2026-11-02
                C公司,前端开发,上海,2026-11-03
                """);

        ImportBatchProcessor.BatchOutcome outcome = processor.process(1L, file, "jobs.csv");

        assertThat(outcome.resumedFromRowNo()).isZero();
        assertThat(outcome.writtenRecords()).isEqualTo(3);
        assertThat(outcome.batches()).isEqualTo(3);
        assertThat(persisted).extracting(ImportTempRecordEntity::getRowNo).containsExactly(2, 3, 4);
        verify(mapper, times(3)).insertTempRecords(anyList());
        verify(mapper, times(3)).incrementTotalRecords(eq(1L), eq(1));
        verify(mapper, never()).insert(any());
        verify(mapper, never()).updateErrorMessage(anyLong(), anyString());
    }

    @Test
    @DisplayName("AC-87 系统级批次失败断点续跑：已提交批次保留，重跑从游标之后继续且不重复")
    void ac87_batchFailure_resumesFromCursor() throws Exception {
        properties.setBatchSize(DataSize.ofBytes(1));
        Path file = writeCsv("""
                公司名称,岗位名称,工作地点,发布日期
                A公司,Java开发,南京,2026-11-01
                B公司,数据分析,杭州,2026-11-02
                C公司,前端开发,上海,2026-11-03
                """);
        AtomicInteger insertCalls = new AtomicInteger();
        when(mapper.insertTempRecords(anyList())).thenAnswer(invocation -> {
            if (insertCalls.incrementAndGet() == 2) {
                throw new IllegalStateException("模拟批次写入失败");
            }
            List<ImportTempRecordEntity> records = invocation.getArgument(0);
            persisted.addAll(records);
            return records.size();
        });

        assertThatThrownBy(() -> processor.process(1L, file, "jobs.csv"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR);
                    assertThat(ex.getMessage()).contains("模拟批次写入失败");
                });
        assertThat(persisted).extracting(ImportTempRecordEntity::getRowNo).containsExactly(2);
        verify(mapper).updateErrorMessage(eq(1L), contains("导入分批处理失败"));

        ImportBatchProcessor.BatchOutcome resumed = processor.process(1L, file, "jobs.csv");

        assertThat(resumed.resumedFromRowNo()).isEqualTo(2);
        assertThat(resumed.writtenRecords()).isEqualTo(2);
        assertThat(resumed.batches()).isEqualTo(2);
        assertThat(persisted).extracting(ImportTempRecordEntity::getRowNo).containsExactly(2, 3, 4);
        verify(mapper, times(4)).insertTempRecords(anyList());
    }

    @Test
    @DisplayName("AC-87 同批次内重复记录标记废弃（公司+岗位+地点+发布日期）")
    void ac87_duplicateWithinBatchMarkedDiscarded() throws Exception {
        properties.setBatchSize(DataSize.ofMegabytes(1));
        Path file = writeCsv("""
                公司名称,岗位名称,工作地点,发布日期
                A公司,Java开发,南京,2026-11-01
                A公司,Java开发,南京,2026-11-01
                B公司,数据分析,杭州,2026-11-02
                """);

        ImportBatchProcessor.BatchOutcome outcome = processor.process(1L, file, "jobs.csv");

        assertThat(outcome.batches()).isEqualTo(1);
        assertThat(persisted).hasSize(3);
        assertThat(persisted.get(0).isDiscardFlag()).isFalse();
        assertThat(persisted.get(1).isDiscardFlag()).isTrue();
        assertThat(persisted.get(1).getErrorDetail()).contains("批内重复");
        assertThat(persisted.get(2).isDiscardFlag()).isFalse();
    }

    private Path writeCsv(String content) throws IOException {
        Path file = tempDir.resolve("jobs.csv");
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }
}
