-- 示例数据：采集任务、需求预测结果与报告名称修复（可重复执行）。
-- 依据：2026-12-05 用户裁决“补示例数据与文档漂移”。
-- 采集执行记录由 import_task(collect_task_id) 承载；本脚本只补配置，执行记录留待调度产生。

INSERT IGNORE INTO collect_task
(id, task_name, source_channel, source_type, target_url, frequency, incremental, enabled, created_by) VALUES
(9001, '长三角软件岗位周度拉取（示例，默认停用）', '江苏省高校就业网', 'FILE',
 'https://example.edu.cn/files/jobs-weekly.xlsx', 'WEEKLY', 1, 0, 'system'),
(9002, '重点企业招聘月度模板（示例，默认停用）', '软数智云目标企业', 'TEMPLATE',
 'templates/job-import-template.xlsx', 'MONTHLY', 1, 0, 'system'),
(9003, 'AI 岗位日报（暂停示例）', '产业资讯站点', 'FILE',
 'https://example.com/ai-jobs-daily.csv', 'DAILY', 1, 0, 'system');

INSERT IGNORE INTO prediction_result
(id, model_type, model_version, period_type, target_period, region, industry, job_family,
 predicted_value, trend_direction, growth_hint, mape, sample_periods, generated_at) VALUES
(9001, 'COMBINED', 'stat-ts-v1', 'QUARTER', '2026Q4', NULL, '软件和信息技术', NULL,
 1680.00, 'UP', '预计较本季度增长约 5.0%', 8.60, 12, NOW()),
(9002, 'COMBINED', 'stat-ts-v1', 'YEAR', '2027', NULL, '软件和信息技术', NULL,
 7200.00, 'FLAT', '预计与今年基本持平', 11.20, 24, NOW());

UPDATE report SET report_name = '2026 年度人才需求分析报告（示例）' WHERE id = 1;
