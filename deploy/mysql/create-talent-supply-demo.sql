-- 人才供给演示数据表（2026-12-08 用户裁决：分析页人才供需比演示口径）。
-- 说明：系统无真实求职/人才供给数据源，本表仅用于演示，供需比=岗位需求量÷周期内供给人数。
CREATE TABLE IF NOT EXISTS `data_db`.`talent_supply_demo` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `stat_month` DATE NOT NULL COMMENT '统计月份（当月 1 日）',
  `supply_count` INT NOT NULL COMMENT '当月人才供给人数（演示数据）',
  `source_note` VARCHAR(100) NOT NULL DEFAULT '演示数据' COMMENT '来源说明',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_talent_supply_month` (`stat_month`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人才供给演示数据（月度）';
