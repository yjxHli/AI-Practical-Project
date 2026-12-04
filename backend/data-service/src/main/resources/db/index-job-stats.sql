-- M4 统计查询联合索引：时间归属 + 重复标记 + 打标状态 + 岗位族
-- 口径见 StatsQueryPolicy（INV-01/02/09）；执行于 data_db（plan.md#4.3 性能保障）。
CREATE INDEX idx_job_stats_scope
    ON job_record (publish_date, duplicate_flag, discard_flag, labeling_status, job_family);
