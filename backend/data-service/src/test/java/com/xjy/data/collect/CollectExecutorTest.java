package com.xjy.data.collect;

import com.xjy.data.mapper.CollectTaskMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.CollectTask;
import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.MappingConfirmCommand;
import com.xjy.data.model.MappingRuleVO;
import com.xjy.data.model.MappingViewVO;
import com.xjy.data.service.ImportTaskService;
import com.xjy.data.service.MappingConfirmService;
import com.xjy.data.service.MappingViewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * T290：定时采集执行测试（下载→创建导入任务→自动映射确认→校验入库，失败显式可重试）。
 * 依据：spec.md#REQ-75、AC-93；plan.md#1.4 AD-15、#4.4 定时任务清单。
 */
class CollectExecutorTest {

    private final CollectTaskMapper collectTaskMapper = mock(CollectTaskMapper.class);
    private final FileFetchClient fileFetchClient = mock(FileFetchClient.class);
    private final ImportTaskService importTaskService = mock(ImportTaskService.class);
    private final MappingViewService mappingViewService = mock(MappingViewService.class);
    private final MappingConfirmService mappingConfirmService = mock(MappingConfirmService.class);
    private final ImportTaskMapper importTaskMapper = mock(ImportTaskMapper.class);
    private CollectExecutor executor;

    private static final String TARGET_URL = "https://data.example.com/jobs.xlsx";
    private static final Path FETCHED_PATH = Path.of("data/collect/jobs.xlsx");

    @BeforeEach
    void setUp() {
        executor = new CollectExecutor(collectTaskMapper, fileFetchClient, importTaskService,
                mappingViewService, mappingConfirmService, importTaskMapper);
    }

    private static CollectTask task(boolean enabled) {
        CollectTask task = new CollectTask();
        task.setId(1L);
        task.setTaskName("每日岗位文件");
        task.setSourceChannel("公开数据源");
        task.setSourceType("FILE");
        task.setTargetUrl(TARGET_URL);
        task.setFrequency("DAILY");
        task.setIncremental(true);
        task.setEnabled(enabled);
        return task;
    }

    private static MappingViewVO mappingView(String companyName, String industry) {
        return new MappingViewVO("IMP-20261128-001", "jobs.xlsx", 1024L, 2,
                List.of("岗位名称", "行业"),
                List.of("Java开发工程师", "互联网"),
                List.of(new MappingRuleVO("岗位名称", "jobName", 99, "AI", null, false),
                        new MappingRuleVO("行业", "industry", 99, "AI", null, false)),
                List.of(new MappingViewVO.CompanyIndustryView(companyName, industry,
                        industry == null)));
    }

    @Test
    @DisplayName("AC-93 定时执行成功：下载文件→创建导入任务→自动映射确认→记录成功与导入量")
    void ac93_executeSuccess() {
        when(collectTaskMapper.findById(1L)).thenReturn(task(true));
        when(fileFetchClient.fetch(TARGET_URL))
                .thenReturn(new FileFetchClient.FetchedFile(FETCHED_PATH, "jobs.xlsx", 2048L));
        when(importTaskService.createFromCollect(FETCHED_PATH, "jobs.xlsx", 2048L, 1L, "公开数据源"))
                .thenReturn(new ImportTaskVO(7L, "IMP-20261128-001", "jobs.xlsx", 2048L, 120,
                        "PENDING", List.of()));
        when(mappingViewService.automatch(7L)).thenReturn(mappingView("A公司", "互联网"));

        executor.execute(1L);

        ArgumentCaptor<MappingConfirmCommand> captor =
                ArgumentCaptor.forClass(MappingConfirmCommand.class);
        verify(mappingConfirmService).confirm(eq(7L), captor.capture());
        assertThat(captor.getValue().rules()).hasSize(2);
        assertThat(captor.getValue().rules().get(0).targetField()).isEqualTo("jobName");
        assertThat(captor.getValue().companyIndustries())
                .containsExactly(new MappingConfirmCommand.Industry("A公司", "互联网", true));
        verify(importTaskMapper).markCollectSuccess(7L, 2048L);
    }

    @Test
    @DisplayName("AC-93 下载失败：显式记录失败任务与诊断信息，不进入映射确认；重试可再次执行")
    void ac93_downloadFailureExplicitAndRetryable() {
        when(collectTaskMapper.findById(1L)).thenReturn(task(true));
        when(fileFetchClient.fetch(TARGET_URL))
                .thenThrow(new IllegalStateException("下载失败：连接超时"))
                .thenReturn(new FileFetchClient.FetchedFile(FETCHED_PATH, "jobs.xlsx", 2048L));
        when(importTaskService.createFromCollect(any(), any(), anyLong(), anyLong(), any()))
                .thenReturn(new ImportTaskVO(7L, "IMP-20261128-001", "jobs.xlsx", 2048L, 120,
                        "PENDING", List.of()));
        when(mappingViewService.automatch(7L)).thenReturn(mappingView("A公司", "互联网"));

        assertThatThrownBy(() -> executor.execute(1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("连接超时");

        verify(importTaskService).createFailedCollectTask(1L, "公开数据源", "下载失败：连接超时");
        verifyNoInteractions(mappingConfirmService);

        executor.execute(1L);
        verify(importTaskService).createFromCollect(FETCHED_PATH, "jobs.xlsx", 2048L, 1L, "公开数据源");
        verify(importTaskMapper).markCollectSuccess(7L, 2048L);
    }

    @Test
    @DisplayName("AC-93 缺省企业行业无法自动确认：显式标记任务采集失败，不静默跳过")
    void ac93_missingIndustryExplicitFailure() {
        when(collectTaskMapper.findById(1L)).thenReturn(task(true));
        when(fileFetchClient.fetch(TARGET_URL))
                .thenReturn(new FileFetchClient.FetchedFile(FETCHED_PATH, "jobs.xlsx", 2048L));
        when(importTaskService.createFromCollect(any(), any(), anyLong(), anyLong(), any()))
                .thenReturn(new ImportTaskVO(7L, "IMP-20261128-001", "jobs.xlsx", 2048L, 120,
                        "PENDING", List.of()));
        when(mappingViewService.automatch(7L)).thenReturn(mappingView("B公司", null));

        assertThatThrownBy(() -> executor.execute(1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("人工确认");

        verify(mappingConfirmService, never()).confirm(anyLong(), any());
        verify(importTaskMapper).markCollectFailure(eq(7L), contains("B公司"));
    }

    @Test
    @DisplayName("AC-93 停用任务不执行：不下载不建任务")
    void ac93_disabledTaskSkipped() {
        when(collectTaskMapper.findById(1L)).thenReturn(task(false));

        executor.execute(1L);

        verifyNoInteractions(fileFetchClient);
        verify(importTaskService, never()).createFromCollect(any(), any(), anyLong(), anyLong(), any());
    }

    @Test
    @DisplayName("AC-93 调度批量执行：单个任务失败不影响其余任务，最终显式抛出失败计数")
    void ac93_executeEnabled_isolatesFailures() {
        CollectTask failed = task(true);
        CollectTask ok = task(true);
        ok.setId(2L);
        when(collectTaskMapper.findAll()).thenReturn(List.of(failed, ok));
        when(collectTaskMapper.findById(1L)).thenReturn(failed);
        when(collectTaskMapper.findById(2L)).thenReturn(ok);
        when(fileFetchClient.fetch(TARGET_URL))
                .thenThrow(new IllegalStateException("下载失败：目标不可达"))
                .thenReturn(new FileFetchClient.FetchedFile(FETCHED_PATH, "jobs.xlsx", 2048L));
        when(importTaskService.createFromCollect(any(), any(), anyLong(), anyLong(), any()))
                .thenReturn(new ImportTaskVO(7L, "IMP-20261128-001", "jobs.xlsx", 2048L, 120,
                        "PENDING", List.of()));
        when(mappingViewService.automatch(7L)).thenReturn(mappingView("A公司", "互联网"));

        assertThatThrownBy(executor::executeEnabled)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("1");

        verify(importTaskService).createFailedCollectTask(1L, "公开数据源", "下载失败：目标不可达");
        verify(importTaskMapper).markCollectSuccess(7L, 2048L);
    }
}
