-- M2 / M2-ac99 分组：清空导入相关数据
-- 破坏性：仅当 E2E_ALLOW_DESTRUCTIVE=1 时由 e2e/support/global-setup.ts 执行
-- 说明：保留 company 主数据，仅清导入批次、岗位、标签映射与打标统计
USE data_db;
SET FOREIGN_KEY_CHECKS = 0;
DELETE FROM data_db.tag_mapping;
DELETE FROM data_db.job_tag;
DELETE FROM data_db.tag_change_log;
DELETE FROM data_db.stat_tag_first_seen;
DELETE FROM data_db.import_temp_record;
DELETE FROM data_db.quality_process_log;
DELETE FROM data_db.job_record;
DELETE FROM data_db.import_task;
SET FOREIGN_KEY_CHECKS = 1;
