package com.xjy.data.service;

import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.ImportOverviewVO;
import com.xjy.data.model.ImportTaskListItemVO;
import com.xjy.data.model.PageVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;

/**
 * 导入概览与任务管理：本周任务按状态分组、今日处理记录与去重后有效记录数、自动分析耗时元数据，
 * 以及导入任务列表与搜索（文件/时间/记录数/状态）。
 * Implements: spec.md#REQ-55、AC-58、AC-83；plan.md#3.2 /imports/overview、/imports/tasks。
 */
@Service
public class ImportOverviewService {

    private final ImportTaskMapper importTaskMapper;
    private final Clock clock;

    public ImportOverviewService(ImportTaskMapper importTaskMapper, Clock clock) {
        this.importTaskMapper = importTaskMapper;
        this.clock = clock;
    }

    /** 统计窗口：本周=周一 00:00 起；今日=当前自然日 [00:00, 次日 00:00)。 */
    public ImportOverviewVO overview() {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);

        ImportTaskMapper.WeekTaskCounts week = importTaskMapper.countWeekTasksByStatus(weekStart);
        ImportTaskMapper.LatestAnalysis analysis = importTaskMapper.findLatestAnalysis();
        return new ImportOverviewVO(
                week.completed(), week.analyzing(), week.pending(),
                importTaskMapper.sumTodayProcessedRecords(dayStart, dayEnd),
                importTaskMapper.countTodayValidRecords(dayStart, dayEnd),
                analysis == null ? null : analysis.analysisDurationMs(),
                analysis == null ? null : analysis.modelVersion(),
                analysis == null ? null : analysis.queuePriority());
    }

    public PageVO<ImportTaskListItemVO> tasks(String keyword, String status, int page, int pageSize) {
        if (page < 1 || pageSize < 1) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "分页参数非法：page=" + page + "，pageSize=" + pageSize);
        }
        String normalizedKeyword = hasText(keyword) ? keyword.trim() : null;
        String normalizedStatus = hasText(status)
                ? ImportTaskStateMachine.parse(status.trim().toUpperCase(Locale.ROOT)).name()
                : null;
        long total = importTaskMapper.countTasks(normalizedKeyword, normalizedStatus);
        List<ImportTaskListItemVO> records = importTaskMapper
                .pageTasks(normalizedKeyword, normalizedStatus, pageSize, (page - 1) * pageSize)
                .stream()
                .map(row -> new ImportTaskListItemVO(row.id(), row.taskCode(), row.fileName(),
                        row.totalRecords() == null ? 0 : row.totalRecords(), row.status(), row.createdAt()))
                .toList();
        return new PageVO<>(records, total);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
