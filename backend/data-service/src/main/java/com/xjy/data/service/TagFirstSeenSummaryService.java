package com.xjy.data.service;

import com.xjy.data.mapper.TagFirstSeenSummaryMapper;
import com.xjy.data.stats.DashboardCache;
import com.xjy.data.stats.StatsQueryPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 标签首次出现汇总重建：事务内清空并重算 stat_tag_first_seen，完成后失效看板缓存。
 * 明细表为唯一事实源，汇总仅作冷查询性能兜底（plan §6.2）。
 * Implements: plan.md#6.2 汇总表兜底；db-design.md#TABLE-48；spec.md#NFR-03。
 */
@Service
public class TagFirstSeenSummaryService {

    private static final Logger log = LoggerFactory.getLogger(TagFirstSeenSummaryService.class);

    private final TagFirstSeenSummaryMapper summaryMapper;
    private final DashboardCache dashboardCache;

    public TagFirstSeenSummaryService(TagFirstSeenSummaryMapper summaryMapper,
                                      DashboardCache dashboardCache) {
        this.summaryMapper = summaryMapper;
        this.dashboardCache = dashboardCache;
    }

    /** 全量重建；返回写入的汇总行数。失败显式抛出，由调度平台告警。 */
    @Transactional
    public int refresh() {
        summaryMapper.clear();
        int rows = summaryMapper.rebuild(StatsQueryPolicy.Scope.LABELED_JOB);
        dashboardCache.invalidate();
        log.info("标签首次出现汇总已重建 rows={}", rows);
        return rows;
    }
}
