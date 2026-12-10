-- 大文件异步分批解析状态（2026-12-05）
-- 目的：超过 import.large-file-threshold 的文件先落任务，由 largeFileOrchestrationJob 分批写入临时表。
USE `data_db`;

ALTER TABLE `import_task`
  ADD COLUMN `batch_status` VARCHAR(16) NULL COMMENT '大文件分批状态 PENDING/RUNNING/COMPLETED/FAILED；NULL=未启用分批' AFTER `status`,
  ADD COLUMN `batch_message` VARCHAR(500) NULL COMMENT '分批处理诊断信息' AFTER `batch_status`;
