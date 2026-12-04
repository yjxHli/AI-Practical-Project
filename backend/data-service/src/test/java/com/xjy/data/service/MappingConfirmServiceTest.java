package com.xjy.data.service;

import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.MappingConfirmCommand;
import com.xjy.storage.LocalDiskFileStorageClient;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T076：保存映射测试（映射+企业行业确认 → 保持待处理，不自动校验；拒绝未确认；放弃终止无部分入库）。
 * Implements: spec.md#REQ-04、AC-05、AC-77、UH-02、UH-04；plan.md#3.2 PUT /imports/tasks/{id}/mapping（spec v2.50.0）。
 */
class MappingConfirmServiceTest {

    @TempDir
    Path tempDir;

    private final ImportTaskMapper mapper = mock(ImportTaskMapper.class);
    private final FieldMappingService fieldMappingService = mock(FieldMappingService.class);
    private ImportTaskMapper.TaskSummary task;
    private MappingConfirmService service;
    private Path sourceFile;

    @BeforeEach
    void setUp() throws IOException {
        sourceFile = tempDir.resolve("jobs.csv");
        Files.writeString(sourceFile, "公司名称,岗位名称\nA公司,Java开发\n", StandardCharsets.UTF_8);
        task = new ImportTaskMapper.TaskSummary(1L, "IMP-1", "jobs.csv", sourceFile.toString(), 24L, 3, "PENDING");
        service = new MappingConfirmService(mapper, fieldMappingService,
                new LocalDiskFileStorageClient(tempDir, Duration.ofHours(1)));
        when(mapper.findTaskById(1L)).thenReturn(task);
    }

    @Test
    @DisplayName("AC-05 保存映射与企业行业：写缓存→回写企业行业→保持待处理，不触发校验入库")
    void ac05_saveMappingAndIndustry_success() {
        when(mapper.findCompanyNamesWithoutIndustry(1L)).thenReturn(List.of("A公司"));
        MappingConfirmCommand command = new MappingConfirmCommand(
                List.of(new MappingConfirmCommand.Rule("岗位名称", "jobName", true),
                        new MappingConfirmCommand.Rule("工作城市", "workLocation", true)),
                List.of(new MappingConfirmCommand.Industry("A公司", "互联网", true)));

        ImportTaskVO result = service.confirm(1L, command);

        verify(fieldMappingService).cacheMapping("岗位名称", "jobName");
        verify(fieldMappingService).cacheMapping("工作城市", "workLocation");
        verify(mapper).upsertCompanyIndustry("A公司", "互联网");
        verify(mapper, never()).updateStatus(anyLong(), anyString(), any(LocalDateTime.class));
        assertThat(result.status()).isEqualTo("PENDING");
        assertThat(result.taskCode()).isEqualTo("IMP-1");
        assertThat(result.companyIndustries()).singleElement().satisfies(industry -> {
            assertThat(industry.companyName()).isEqualTo("A公司");
            assertThat(industry.matchedIndustry()).isEqualTo("互联网");
            assertThat(industry.needConfirm()).isFalse();
        });
    }

    @Test
    @DisplayName("AC-05 文件已提供行业：无需企业行业确认即可保存，不回写企业表")
    void ac05_fileProvidedIndustry_noIndustryConfirmationNeeded() {
        when(mapper.findCompanyNamesWithoutIndustry(1L)).thenReturn(List.of());
        MappingConfirmCommand command = new MappingConfirmCommand(
                List.of(new MappingConfirmCommand.Rule("岗位名称", "jobName", true)), List.of());

        ImportTaskVO result = service.confirm(1L, command);

        assertThat(result.status()).isEqualTo("PENDING");
        verify(mapper, never()).upsertCompanyIndustry(anyString(), anyString());
        verify(mapper, never()).updateStatus(anyLong(), anyString(), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("AC-05 缺省行业未确认：保存被拒绝，不写缓存、不发生状态流转")
    void ac05_missingIndustryConfirmation_rejected() {
        when(mapper.findCompanyNamesWithoutIndustry(1L)).thenReturn(List.of("A公司"));
        MappingConfirmCommand command = new MappingConfirmCommand(
                List.of(new MappingConfirmCommand.Rule("岗位名称", "jobName", true)), List.of());

        assertThatThrownBy(() -> service.confirm(1L, command))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
                    assertThat(ex.getMessage()).contains("企业行业未确认").contains("A公司");
                });
        verify(mapper, never()).updateStatus(anyLong(), anyString(), any(LocalDateTime.class));
        verify(fieldMappingService, never()).cacheMapping(anyString(), anyString());
    }

    @Test
    @DisplayName("AC-05 存在未确认字段：保存被拒绝并指明源字段，不产生副作用")
    void ac05_unconfirmedRule_rejected() {
        MappingConfirmCommand command = new MappingConfirmCommand(
                List.of(new MappingConfirmCommand.Rule("岗位名称", null, false)), List.of());

        assertThatThrownBy(() -> service.confirm(1L, command))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
                    assertThat(ex.getMessage()).contains("未确认").contains("岗位名称");
                });
        verify(mapper, never()).updateStatus(anyLong(), anyString(), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("AC-05 多个源字段映射到同一标准字段：显式拒绝（避免覆盖）")
    void ac05_duplicateTargetField_rejected() {
        when(mapper.findCompanyNamesWithoutIndustry(1L)).thenReturn(List.of());
        MappingConfirmCommand command = new MappingConfirmCommand(
                List.of(new MappingConfirmCommand.Rule("岗位名称", "jobName", true),
                        new MappingConfirmCommand.Rule("职位名称", "jobName", true)), List.of());

        assertThatThrownBy(() -> service.confirm(1L, command))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("同一标准字段");
    }

    @Test
    @DisplayName("UH-02 用户放弃匹配：删除临时任务与临时文件，终止导入且不触发任何入库")
    void uh02_discard_terminatesWithoutPartialIngest() {
        service.discard(1L);

        assertThat(Files.exists(sourceFile)).isFalse();
        verify(mapper).deleteTempRecords(1L);
        verify(mapper).deleteTask(1L);
        verify(mapper, never()).updateStatus(anyLong(), anyString(), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("AC-05 非待处理任务不可保存/放弃：显式 409")
    void ac05_nonPendingTask_rejectedByStateMachine() {
        ImportTaskMapper.TaskSummary processed = new ImportTaskMapper.TaskSummary(
                1L, "IMP-1", "jobs.csv", sourceFile.toString(), 24L, 3, "PROCESSED");
        when(mapper.findTaskById(1L)).thenReturn(processed);
        MappingConfirmCommand command = new MappingConfirmCommand(
                List.of(new MappingConfirmCommand.Rule("岗位名称", "jobName", true)), List.of());

        assertThatThrownBy(() -> service.confirm(1L, command))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        assertThatThrownBy(() -> service.discard(1L))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        verify(mapper, never()).deleteTask(eq(1L));
    }
}
