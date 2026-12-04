package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 全局功能状态 Mapper：数据更新通知与同步状态由导入任务派生（不建独立同步状态表）。
 * Implements: spec.md#REQ-40；db-design.md §9（数据同步季度更新口径，由 import_task 派生）。
 */
@Mapper
public interface GlobalStatusMapper {

    /** 最近一次导入完成时间（无完成记录时为空，不伪造时间）。 */
    @Select("SELECT MAX(finished_at) FROM import_task WHERE status = 'COMPLETED'")
    LocalDateTime latestCompletedAt();

    /** 最近导入完成/失败提醒（按结束时间倒序，最多 limit 条）。 */
    @Select("SELECT task_code, status, total_records, finished_at FROM import_task"
            + " WHERE status IN ('COMPLETED', 'FAILED') AND finished_at IS NOT NULL"
            + " ORDER BY finished_at DESC LIMIT #{limit}")
    @ConstructorArgs({
            @Arg(column = "task_code", javaType = String.class),
            @Arg(column = "status", javaType = String.class),
            @Arg(column = "total_records", javaType = Integer.class),
            @Arg(column = "finished_at", javaType = LocalDateTime.class)
    })
    List<ImportTaskNotice> recentNotices(@Param("limit") int limit);

    /** 导入任务提醒原始行（服务层组装用户可读文案）。 */
    record ImportTaskNotice(String taskCode, String status, Integer totalRecords, LocalDateTime finishedAt) {
    }
}
