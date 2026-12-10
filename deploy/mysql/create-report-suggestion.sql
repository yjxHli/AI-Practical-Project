-- 报告与专业调整建议关联（2026-12-05）
-- 目的：报告编制时手动多选建议，建议清单可按关联报告过滤。
USE `data_db`;

CREATE TABLE IF NOT EXISTS `report_suggestion` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `report_id` BIGINT UNSIGNED NOT NULL,
  `suggestion_id` BIGINT UNSIGNED NOT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_report_suggestion` (`report_id`, `suggestion_id`),
  KEY `idx_report_suggestion_suggestion` (`suggestion_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
