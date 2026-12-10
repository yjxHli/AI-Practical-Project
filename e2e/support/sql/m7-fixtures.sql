-- M7 报告/成果/模型/采集/质量用例的隔离夹具（E2E_GROUP=m7）。
-- 清理上一轮 E2E 残留后，插入一份“无评审进度”的历史报告，供 AC-63 验证发起评审补写四级进度。
-- 所有 E2E 数据统一带 E2E- / E2E-M7 前缀，便于 global-teardown 定向清理。

USE data_db;

DELETE rs FROM report_suggestion rs
  JOIN report r ON r.id = rs.report_id
 WHERE r.report_name LIKE 'E2E-%';
DELETE FROM data_db.report WHERE report_name LIKE 'E2E-%';
DELETE FROM data_db.import_task WHERE source_channel = 'E2E-M7';
DELETE FROM data_db.collect_task
 WHERE source_channel = 'E2E-M7' OR task_name LIKE 'E2E-M7-%';
DELETE FROM curriculum_db.course_attachment WHERE original_name LIKE 'E2E-%';
DELETE mq FROM ai_db.model_quota mq
  JOIN ai_db.model_config mc ON mc.id = mq.model_id
 WHERE mc.model_name LIKE 'E2E-%';
DELETE FROM ai_db.model_config WHERE model_name LIKE 'E2E-%';
DELETE FROM user_db.sys_account WHERE account_name LIKE 'e2e\_m7\_%';

INSERT INTO data_db.report
  (report_code, report_name, format, report_status, version_tag, summary, cover_period, page_count)
VALUES
  ('RPT-E2E-M7-001', 'E2E-AC63-历史报告（无评审进度）', 'PDF', 'REVIEWING', 'BRIEFING',
   'E2E 历史报告夹具：验证无评审进度时可发起评审并补写四级进度', '2026', 3);
