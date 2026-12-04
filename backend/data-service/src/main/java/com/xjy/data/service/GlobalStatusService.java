package com.xjy.data.service;

import com.xjy.data.mapper.GlobalStatusMapper;
import com.xjy.data.model.NotificationVO;
import com.xjy.data.model.SyncStatusVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 全局功能：数据更新通知与同步状态（由导入任务派生，实时读取，不缓存）。
 * Implements: spec.md#REQ-40；plan.md#3.2 /api/v1/global/notifications、/api/v1/global/data-sync-status。
 */
@Service
public class GlobalStatusService {

    public static final String QUARTER_UPDATE_LABEL = "季度更新";
    private static final int NOTIFICATION_LIMIT = 5;
    private static final String STATUS_COMPLETED = "COMPLETED";

    private final GlobalStatusMapper globalStatusMapper;

    public GlobalStatusService(GlobalStatusMapper globalStatusMapper) {
        this.globalStatusMapper = globalStatusMapper;
    }

    public List<NotificationVO> notifications() {
        return globalStatusMapper.recentNotices(NOTIFICATION_LIMIT).stream()
                .map(GlobalStatusService::toNotification)
                .toList();
    }

    /** 最近更新时间取最近一次导入完成时间；无记录时为空，标签始终展示季度更新口径。 */
    public SyncStatusVO syncStatus() {
        return new SyncStatusVO(globalStatusMapper.latestCompletedAt(), QUARTER_UPDATE_LABEL);
    }

    private static NotificationVO toNotification(GlobalStatusMapper.ImportTaskNotice notice) {
        String message = STATUS_COMPLETED.equals(notice.status())
                ? "数据导入完成：" + notice.taskCode() + "（共 " + recordsOf(notice) + " 条记录）"
                : "数据导入失败：" + notice.taskCode();
        return new NotificationVO(notice.taskCode(), notice.status(), message, notice.finishedAt());
    }

    private static int recordsOf(GlobalStatusMapper.ImportTaskNotice notice) {
        return notice.totalRecords() == null ? 0 : notice.totalRecords();
    }
}
