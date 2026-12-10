package com.xjy.data.collect;

import com.xjy.data.mapper.CollectTaskMapper;
import com.xjy.data.mapper.DataQualityCardMapper;
import com.xjy.data.model.CollectExecutionVO;
import com.xjy.data.model.CollectTask;
import com.xjy.data.model.CollectTaskCommand;
import com.xjy.data.model.CollectTaskVO;
import com.xjy.data.service.CollectTaskService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T288：采集任务配置与执行记录测试（AC-93）。
 * 依据：spec.md#REQ-75、AC-93；plan.md#1.4 AD-15；db-design.md#TABLE-41、TABLE-12（执行记录并入）。
 */
class CollectTaskServiceTest {

    private final CollectTaskMapper collectTaskMapper = mock(CollectTaskMapper.class);
    private final DataQualityCardMapper dataQualityCardMapper = mock(DataQualityCardMapper.class);
    private CollectTaskService service;

    @BeforeEach
    void setUp() {
        service = new CollectTaskService(collectTaskMapper, dataQualityCardMapper,
                Clock.systemUTC());
    }

    private static CollectTaskCommand command(String sourceType, String frequency, String targetUrl) {
        return new CollectTaskCommand("每日岗位文件", "公开数据源", sourceType, targetUrl, frequency,
                true, true);
    }

    @Test
    @DisplayName("AC-93 新增采集任务：保存配置并返回任务信息（含来源渠道与频率）")
    void ac93_createCollectTask() {
        doAnswer(invocation -> {
            ((CollectTask) invocation.getArgument(0)).setId(1L);
            return 1;
        }).when(collectTaskMapper).insert(any(CollectTask.class));

        CollectTaskVO created = service.create(command("FILE", "DAILY", "https://data.example.com/jobs.xlsx"),
                "analyst");

        assertThat(created.id()).isEqualTo(1L);
        assertThat(created.taskName()).isEqualTo("每日岗位文件");
        assertThat(created.sourceChannel()).isEqualTo("公开数据源");
        assertThat(created.sourceType()).isEqualTo("FILE");
        assertThat(created.frequency()).isEqualTo("DAILY");
        assertThat(created.enabled()).isTrue();
        assertThat(created.createdBy()).isEqualTo("analyst");
        verify(collectTaskMapper).insert(any(CollectTask.class));
    }

    @Test
    @DisplayName("AC-93 修改采集任务：更新配置（停用）并返回最新状态")
    void ac93_updateCollectTask() {
        when(collectTaskMapper.findById(1L)).thenReturn(existingTask());
        CollectTaskCommand update = new CollectTaskCommand("每周岗位文件", "公开数据源", "TEMPLATE",
                null, "WEEKLY", false, false);

        CollectTaskVO updated = service.update(1L, update);

        assertThat(updated.taskName()).isEqualTo("每周岗位文件");
        assertThat(updated.frequency()).isEqualTo("WEEKLY");
        assertThat(updated.incremental()).isFalse();
        assertThat(updated.enabled()).isFalse();
        verify(collectTaskMapper).update(any(CollectTask.class));
    }

    @Test
    @DisplayName("AC-93 执行记录按时间倒序返回成功/失败与导入量")
    void ac93_executionsDescending() {
        when(collectTaskMapper.findById(1L)).thenReturn(existingTask());
        when(collectTaskMapper.findExecutions(1L)).thenReturn(List.of(
                new CollectExecutionVO("IMP-20261128-002", "FAILED", 1024L, 0,
                        "下载失败：连接超时", LocalDateTime.of(2026, 11, 28, 9, 0)),
                new CollectExecutionVO("IMP-20261127-001", "SUCCESS", 2048L, 120,
                        null, LocalDateTime.of(2026, 11, 27, 9, 0))));

        List<CollectExecutionVO> executions = service.executions(1L);

        assertThat(executions).extracting(CollectExecutionVO::collectStatus)
                .containsExactly("FAILED", "SUCCESS");
        assertThat(executions.get(0).errorMessage()).contains("下载失败");
        assertThat(executions.get(1).totalRecords()).isEqualTo(120);
    }

    @Test
    @DisplayName("AC-93 非法配置显式拒绝：频率/来源类型非法、名称缺失、文件拉取缺目标地址均不落库")
    void ac93_invalidConfigRejected() {
        assertRejected(command("FILE", "HOURLY", "https://data.example.com/jobs.xlsx"));
        assertRejected(command("CRAWLER", "DAILY", "https://data.example.com/jobs.xlsx"));
        assertRejected(new CollectTaskCommand(" ", "公开数据源", "FILE", "https://x", "DAILY", true, true));
        assertRejected(command("FILE", "DAILY", " "));

        verify(collectTaskMapper, never()).insert(any(CollectTask.class));
    }

    @Test
    @DisplayName("AC-93 任务不存在：修改/删除/执行记录查询显式 404")
    void ac93_missingTaskNotFound() {
        when(collectTaskMapper.findById(9L)).thenReturn(null);

        assertNotFound(() -> service.update(9L, command("TEMPLATE", "DAILY", null)));
        assertNotFound(() -> service.delete(9L));
        assertNotFound(() -> service.executions(9L));
        verify(collectTaskMapper, never()).deleteById(anyLong());
    }

    private void assertRejected(CollectTaskCommand command) {
        assertThatThrownBy(() -> service.create(command, "analyst"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).getErrorCode())
                        .isEqualTo(ErrorCode.PARAM_INVALID));
    }

    private void assertNotFound(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).getErrorCode())
                        .isEqualTo(ErrorCode.NOT_FOUND));
    }

    private static CollectTask existingTask() {
        CollectTask task = new CollectTask();
        task.setId(1L);
        task.setTaskName("每日岗位文件");
        task.setSourceChannel("公开数据源");
        task.setSourceType("FILE");
        task.setTargetUrl("https://data.example.com/jobs.xlsx");
        task.setFrequency("DAILY");
        task.setIncremental(true);
        task.setEnabled(true);
        task.setCreatedBy("analyst");
        return task;
    }
}
