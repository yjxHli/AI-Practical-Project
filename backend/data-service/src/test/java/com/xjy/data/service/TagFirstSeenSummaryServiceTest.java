package com.xjy.data.service;

import com.xjy.data.mapper.TagFirstSeenSummaryMapper;
import com.xjy.data.stats.DashboardCache;
import com.xjy.data.stats.StatsQueryPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 标签首次出现汇总重建测试：清空→重算→失效看板缓存；失败显式抛出且不失效缓存。
 * Implements: plan.md#6.2 汇总表兜底；db-design.md#TABLE-48；spec.md#NFR-03。
 */
class TagFirstSeenSummaryServiceTest {

    private final TagFirstSeenSummaryMapper summaryMapper = mock(TagFirstSeenSummaryMapper.class);
    private final DashboardCache dashboardCache = mock(DashboardCache.class);
    private final TagFirstSeenSummaryService service =
            new TagFirstSeenSummaryService(summaryMapper, dashboardCache);

    @Test
    void refresh_clearsRebuildsAndInvalidatesCache() {
        when(summaryMapper.rebuild(StatsQueryPolicy.Scope.LABELED_JOB)).thenReturn(512_000);

        int rows = service.refresh();

        assertThat(rows).isEqualTo(512_000);
        var order = inOrder(summaryMapper, dashboardCache);
        order.verify(summaryMapper).clear();
        order.verify(summaryMapper).rebuild(StatsQueryPolicy.Scope.LABELED_JOB);
        order.verify(dashboardCache).invalidate();
    }

    @Test
    void refresh_failureIsExplicitAndKeepsCacheVersion() {
        when(summaryMapper.rebuild(StatsQueryPolicy.Scope.LABELED_JOB))
                .thenThrow(new IllegalStateException("重建失败"));

        assertThatThrownBy(service::refresh)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("重建失败");
        verify(dashboardCache, never()).invalidate();
    }
}
