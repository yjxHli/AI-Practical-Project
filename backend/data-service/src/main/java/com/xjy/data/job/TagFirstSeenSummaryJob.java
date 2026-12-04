package com.xjy.data.job;

import com.xjy.data.service.TagFirstSeenSummaryService;
import com.xxl.job.core.handler.annotation.XxlJob;
import org.springframework.stereotype.Component;

/**
 * 标签首次出现汇总刷新 Job（XXL-Job）：供 skill-heat/skill-ranking 冷查询使用。
 * Implements: plan.md#6.2 汇总表兜底、#4.4 定时任务；db-design.md#TABLE-48；spec.md#NFR-03。
 */
@Component
public class TagFirstSeenSummaryJob {

    private final TagFirstSeenSummaryService summaryService;

    public TagFirstSeenSummaryJob(TagFirstSeenSummaryService summaryService) {
        this.summaryService = summaryService;
    }

    @XxlJob("tagFirstSeenSummaryJob")
    public void refresh() {
        summaryService.refresh();
    }
}
