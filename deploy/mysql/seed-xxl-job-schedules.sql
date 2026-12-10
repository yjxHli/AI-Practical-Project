-- XXL-Job 执行器分组与调度任务初始化（可重复执行）。
-- 依据：plan.md#4.4 定时任务；2026-12-05 用户裁决“恢复 XXL-Job 调度”。
-- 说明：服务端通过 @XxlJob 注册 BEAN handler，本脚本补齐 admin 侧的执行器分组与调度配置。

INSERT IGNORE INTO xxl_job.xxl_job_group
(id, app_name, title, address_type, address_list, update_time) VALUES
(2, 'ai-service', 'ai-service', 0, NULL, NOW()),
(3, 'user-service', 'user-service', 0, NULL, NOW());

INSERT IGNORE INTO xxl_job.xxl_job_info
(id, job_group, job_desc, add_time, update_time, author, alarm_email,
 schedule_type, schedule_conf, misfire_strategy, executor_route_strategy,
 executor_handler, executor_param, executor_block_strategy, executor_timeout,
 executor_fail_retry_count, glue_type, glue_source, glue_remark, glue_updatetime,
 child_jobid, trigger_status, trigger_last_time, trigger_next_time) VALUES
(2, 1, '导入超时清理（每 5 分钟扫描 30 分钟未处理任务）', NOW(), NOW(), 'system', '',
 'CRON', '0 */5 * * * ?', 'DO_NOTHING', 'FIRST',
 'importTimeoutCleanupJob', '', 'SERIAL_EXECUTION', 0,
 0, 'BEAN', '', '', NOW(), '', 1, 0, 0),
(3, 1, '打标失败重试扫描（每 10 分钟）', NOW(), NOW(), 'system', '',
 'CRON', '0 */10 * * * ?', 'DO_NOTHING', 'FIRST',
 'taggingRetryScanJob', '', 'SERIAL_EXECUTION', 0,
 0, 'BEAN', '', '', NOW(), '', 1, 0, 0),
(4, 1, '大文件分批处理编排（每分钟）', NOW(), NOW(), 'system', '',
 'CRON', '0 * * * * ?', 'DO_NOTHING', 'FIRST',
 'largeFileOrchestrationJob', '', 'SERIAL_EXECUTION', 0,
 0, 'BEAN', '', '', NOW(), '', 1, 0, 0),
(5, 1, '导入批次最终一致对账（每日 02:00）', NOW(), NOW(), 'system', '',
 'CRON', '0 0 2 * * ?', 'DO_NOTHING', 'FIRST',
 'reconcileJob', '', 'SERIAL_EXECUTION', 0,
 0, 'BEAN', '', '', NOW(), '', 1, 0, 0),
(6, 1, '采集任务定时执行（每 10 分钟）', NOW(), NOW(), 'system', '',
 'CRON', '0 */10 * * * ?', 'DO_NOTHING', 'FIRST',
 'collectionScheduleJob', '', 'SERIAL_EXECUTION', 0,
 0, 'BEAN', '', '', NOW(), '', 1, 0, 0),
(7, 2, '模型配额月度统计与预警（每月 1 日 01:00）', NOW(), NOW(), 'system', '',
 'CRON', '0 0 1 1 * ?', 'DO_NOTHING', 'FIRST',
 'quotaMonthlyStatsJob', '', 'SERIAL_EXECUTION', 0,
 0, 'BEAN', '', '', NOW(), '', 1, 0, 0),
(8, 3, '审计日志 90 天清理（每日 03:00）', NOW(), NOW(), 'system', '',
 'CRON', '0 0 3 * * ?', 'DO_NOTHING', 'FIRST',
 'auditLogCleanupJob', '', 'SERIAL_EXECUTION', 0,
 0, 'BEAN', '', '', NOW(), '', 1, 0, 0);
