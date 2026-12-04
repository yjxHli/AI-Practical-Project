package com.xjy.data.service;

import com.xjy.data.mapper.GlobalStatusMapper;
import com.xjy.data.model.NotificationVO;
import com.xjy.data.model.SyncStatusVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T055：全局功能服务测试（通知文案与同步状态口径）。
 * Implements: spec.md#REQ-40。
 */
class GlobalStatusServiceTest {

    private final GlobalStatusMapper mapper = mock(GlobalStatusMapper.class);
    private final GlobalStatusService service = new GlobalStatusService(mapper);

    @Test
    @DisplayName("REQ-40 通知文案：完成展示记录数，失败仅展示任务号（最多 5 条）")
    void req40_notifications_buildUserReadableMessages() {
        LocalDateTime occurredAt = LocalDateTime.of(2026, 11, 20, 10, 0);
        when(mapper.recentNotices(5)).thenReturn(List.of(
                new GlobalStatusMapper.ImportTaskNotice("IMP-1", "COMPLETED", 120, occurredAt),
                new GlobalStatusMapper.ImportTaskNotice("IMP-2", "FAILED", null, occurredAt.minusHours(1))));

        List<NotificationVO> notifications = service.notifications();

        assertThat(notifications).hasSize(2);
        assertThat(notifications.get(0))
                .extracting(NotificationVO::taskCode, NotificationVO::status, NotificationVO::message)
                .containsExactly("IMP-1", "COMPLETED", "数据导入完成：IMP-1（共 120 条记录）");
        assertThat(notifications.get(1).message()).isEqualTo("数据导入失败：IMP-2");
        verify(mapper).recentNotices(5);
    }

    @Test
    @DisplayName("REQ-40 同步状态：取最近导入完成时间并附加「季度更新」标签")
    void req40_syncStatus_returnsLatestCompletedAtAndQuarterLabel() {
        LocalDateTime latest = LocalDateTime.of(2026, 11, 20, 10, 0);
        when(mapper.latestCompletedAt()).thenReturn(latest);

        SyncStatusVO status = service.syncStatus();

        assertThat(status.lastUpdatedAt()).isEqualTo(latest);
        assertThat(status.label()).isEqualTo("季度更新");
    }

    @Test
    @DisplayName("REQ-40 无导入完成记录：最近更新为空但仍展示「季度更新」标签")
    void req40_syncStatus_withoutData_keepsQuarterLabel() {
        when(mapper.latestCompletedAt()).thenReturn(null);

        SyncStatusVO status = service.syncStatus();

        assertThat(status.lastUpdatedAt()).isNull();
        assertThat(status.label()).isEqualTo("季度更新");
    }
}
