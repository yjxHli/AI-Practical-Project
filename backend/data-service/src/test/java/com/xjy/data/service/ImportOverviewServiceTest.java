package com.xjy.data.service;

import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.ImportOverviewVO;
import com.xjy.data.model.ImportTaskListItemVO;
import com.xjy.data.model.PageVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T090：导入概览与任务管理服务测试（本周/今日统计窗口、最近分析元数据、任务列表分页与搜索）。
 * Implements: spec.md#REQ-55、AC-58、AC-83。
 */
class ImportOverviewServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private static final LocalDateTime WEEK_START = LocalDateTime.of(2026, 11, 23, 0, 0);
    private static final LocalDateTime DAY_START = LocalDateTime.of(2026, 11, 27, 0, 0);

    private final ImportTaskMapper importTaskMapper = mock(ImportTaskMapper.class);
    private ImportOverviewService service;

    @BeforeEach
    void setUp() {
        service = new ImportOverviewService(importTaskMapper, CLOCK);
    }

    @Test
    @DisplayName("AC-83 概览统计：本周任务按周一 00:00 起分组（已完成/分析中/待处理），今日处理与有效记录按自然日区间统计，耗时取最近一次分析")
    void ac83_overview_weekAndDayWindows() {
        when(importTaskMapper.countWeekTasksByStatus(WEEK_START))
                .thenReturn(new ImportTaskMapper.WeekTaskCounts(4L, 2L, 1L));
        when(importTaskMapper.sumTodayProcessedRecords(DAY_START, DAY_START.plusDays(1))).thenReturn(50L);
        when(importTaskMapper.countTodayValidRecords(DAY_START, DAY_START.plusDays(1))).thenReturn(42L);
        when(importTaskMapper.findLatestAnalysis())
                .thenReturn(new ImportTaskMapper.LatestAnalysis(45_000L, "model-v1", "HIGH"));

        ImportOverviewVO overview = service.overview();

        verify(importTaskMapper).countWeekTasksByStatus(WEEK_START);
        verify(importTaskMapper).sumTodayProcessedRecords(DAY_START, DAY_START.plusDays(1));
        verify(importTaskMapper).countTodayValidRecords(DAY_START, DAY_START.plusDays(1));
        assertThat(overview.weekCompletedCount()).isEqualTo(4);
        assertThat(overview.weekAnalyzingCount()).isEqualTo(2);
        assertThat(overview.weekPendingCount()).isEqualTo(1);
        assertThat(overview.todayProcessedRecords()).isEqualTo(50);
        assertThat(overview.todayValidRecords()).isEqualTo(42);
        assertThat(overview.analysisDurationMs()).isEqualTo(45_000L);
        assertThat(overview.modelVersion()).isEqualTo("model-v1");
        assertThat(overview.queuePriority()).isEqualTo("HIGH");
    }

    @Test
    @DisplayName("AC-83 尚无自动分析记录：耗时/模型版本/队列优先级显式为 null，不伪造默认值")
    void ac83_overview_noAnalysisExplicitNull() {
        when(importTaskMapper.countWeekTasksByStatus(WEEK_START))
                .thenReturn(new ImportTaskMapper.WeekTaskCounts(0L, 0L, 0L));
        when(importTaskMapper.sumTodayProcessedRecords(DAY_START, DAY_START.plusDays(1))).thenReturn(0L);
        when(importTaskMapper.countTodayValidRecords(DAY_START, DAY_START.plusDays(1))).thenReturn(0L);
        when(importTaskMapper.findLatestAnalysis()).thenReturn(null);

        ImportOverviewVO overview = service.overview();

        assertThat(overview.analysisDurationMs()).isNull();
        assertThat(overview.modelVersion()).isNull();
        assertThat(overview.queuePriority()).isNull();
    }

    @Test
    @DisplayName("AC-58 任务列表与搜索：keyword 去空格、状态归一为大写后下推过滤，分页 offset 正确，total 与实际一致")
    void ac58_taskList_filterAndPagination() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 11, 27, 9, 30);
        when(importTaskMapper.pageTasks("jobs", "COMPLETED", 5, 5)).thenReturn(List.of(
                new ImportTaskMapper.TaskListRow(7L, "IMP-20261127-007", "jobs.xlsx", 10,
                        "COMPLETED", createdAt)));
        when(importTaskMapper.countTasks("jobs", "COMPLETED")).thenReturn(6L);

        PageVO<ImportTaskListItemVO> page = service.tasks("  jobs  ", "completed", 2, 5);

        verify(importTaskMapper).pageTasks("jobs", "COMPLETED", 5, 5);
        verify(importTaskMapper).countTasks("jobs", "COMPLETED");
        assertThat(page.total()).isEqualTo(6);
        assertThat(page.records()).hasSize(1);
        assertThat(page.records().get(0).id()).isEqualTo(7);
        assertThat(page.records().get(0).taskCode()).isEqualTo("IMP-20261127-007");
        assertThat(page.records().get(0).fileName()).isEqualTo("jobs.xlsx");
        assertThat(page.records().get(0).totalRecords()).isEqualTo(10);
        assertThat(page.records().get(0).status()).isEqualTo("COMPLETED");
        assertThat(page.records().get(0).createdAt()).isEqualTo(createdAt);
    }

    @Test
    @DisplayName("AC-58 分页非法/未知状态：显式 400，不静默返回空页")
    void ac58_invalidQuery_rejected() {
        assertThatThrownBy(() -> service.tasks(null, null, 0, 10))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.tasks(null, null, 1, 0))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.tasks(null, "UNKNOWN", 1, 10))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }
}
