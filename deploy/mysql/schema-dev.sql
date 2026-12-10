-- 开发环境四库表结构（依据 db-design.md v1.20.0 生成）
-- 仅用于本机开发/联调；不含外键、CHECK 与索引优化。

CREATE DATABASE IF NOT EXISTS `user_db` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS `ai_db` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS `data_db` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS `curriculum_db` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

USE `user_db`;
CREATE TABLE IF NOT EXISTS `sys_account` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `account_name` VARCHAR(64) NOT NULL,
  `name` VARCHAR(64) NOT NULL,
  `employee_no` VARCHAR(64) NOT NULL,
  `department` VARCHAR(128) NOT NULL,
  `city` VARCHAR(64) NOT NULL,
  `role_code` VARCHAR(32) NOT NULL,
  `data_scope` VARCHAR(32) NOT NULL,
  `permission_note` VARCHAR(255) DEFAULT NULL,
  `status` VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  `password_hash` VARCHAR(255) NOT NULL,
  `last_login_at` DATETIME DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_account_account_name` (`account_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `key_operation_approval` (
  `approval_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `operation_type` VARCHAR(64) NOT NULL,
  `payload` JSON NOT NULL,
  `submitter_id` BIGINT UNSIGNED NOT NULL,
  `reviewer_id` BIGINT UNSIGNED DEFAULT NULL,
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  `review_comment` VARCHAR(255) DEFAULT NULL,
  `created_at` DATETIME NOT NULL,
  `reviewed_at` DATETIME DEFAULT NULL,
  PRIMARY KEY (`approval_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `operation_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `log_type` VARCHAR(16) NOT NULL DEFAULT 'OPERATION',
  `account_id` BIGINT UNSIGNED DEFAULT NULL,
  `employee_no` VARCHAR(64) DEFAULT NULL,
  `account_name` VARCHAR(64) DEFAULT NULL,
  `login_result` VARCHAR(16) DEFAULT NULL,
  `client_info` VARCHAR(255) DEFAULT NULL,
  `operate_time` DATETIME NOT NULL,
  `operate_content` VARCHAR(500) NOT NULL,
  `request_path` VARCHAR(255) DEFAULT NULL,
  `trace_id` VARCHAR(64) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

USE `ai_db`;
CREATE TABLE IF NOT EXISTS `model_config` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `model_name` VARCHAR(128) NOT NULL,
  `provider` VARCHAR(64) NOT NULL,
  `access_type` VARCHAR(16) NOT NULL,
  `base_url` VARCHAR(255) NOT NULL,
  `api_key_cipher` VARCHAR(512) NOT NULL,
  `status` VARCHAR(16) NOT NULL,
  `route_role` VARCHAR(16) DEFAULT NULL,
  `route_trigger_json` JSON DEFAULT NULL,
  `route_enabled` TINYINT(1) NOT NULL DEFAULT 0,
  `remark` VARCHAR(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `model_quota` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `model_id` BIGINT UNSIGNED NOT NULL,
  `quota_month` CHAR(7) NOT NULL,
  `monthly_token_quota` BIGINT NOT NULL,
  `used_tokens` BIGINT NOT NULL DEFAULT 0,
  `alert_threshold_pct` DECIMAL(5,2) NOT NULL DEFAULT 80.00,
  `notify_method` VARCHAR(16) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `ai_call_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `task_type` VARCHAR(32) NOT NULL,
  `biz_ref` VARCHAR(64) DEFAULT NULL,
  `model_id` BIGINT UNSIGNED DEFAULT NULL,
  `request_digest` VARCHAR(500) NOT NULL,
  `duration_ms` INT DEFAULT NULL,
  `call_status` VARCHAR(16) NOT NULL,
  `error_code` VARCHAR(64) DEFAULT NULL,
  `error_message` VARCHAR(1000) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

USE `data_db`;
CREATE TABLE IF NOT EXISTS `import_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `task_code` VARCHAR(32) NOT NULL,
  `file_name` VARCHAR(255) DEFAULT NULL,
  `file_object_key` VARCHAR(255) DEFAULT NULL,
  `file_size_bytes` BIGINT DEFAULT NULL,
  `source_channel` VARCHAR(64) DEFAULT NULL,
  `collect_task_id` BIGINT UNSIGNED DEFAULT NULL,
  `collect_status` VARCHAR(16) DEFAULT NULL,
  `fetched_bytes` BIGINT DEFAULT NULL,
  `total_records` INT NOT NULL DEFAULT 0,
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  `batch_status` VARCHAR(16) DEFAULT NULL,
  `batch_message` VARCHAR(500) DEFAULT NULL,
  `confirmed_at` DATETIME DEFAULT NULL,
  `validated_at` DATETIME DEFAULT NULL,
  `analyzed_at` DATETIME DEFAULT NULL,
  `finished_at` DATETIME DEFAULT NULL,
  `analysis_duration_ms` INT DEFAULT NULL,
  `model_version` VARCHAR(64) DEFAULT NULL,
  `queue_priority` VARCHAR(16) DEFAULT NULL,
  `mapping_json` JSON DEFAULT NULL,
  `version` INT NOT NULL DEFAULT 1,
  `error_message` VARCHAR(1000) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_import_task_task_code` (`task_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `import_temp_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `task_id` BIGINT UNSIGNED NOT NULL,
  `row_no` INT NOT NULL,
  `raw_payload_json` JSON NOT NULL,
  `validation_status` VARCHAR(8) NOT NULL DEFAULT 'FAIL',
  `discard_flag` TINYINT(1) NOT NULL DEFAULT 0,
  `error_detail` VARCHAR(500) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `job_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `task_id` BIGINT UNSIGNED DEFAULT NULL,
  `company_id` BIGINT UNSIGNED NOT NULL,
  `company_name` VARCHAR(255) NOT NULL,
  `job_name` VARCHAR(255) NOT NULL,
  `work_city` VARCHAR(64) NOT NULL,
  `province` VARCHAR(64) NOT NULL,
  `district` VARCHAR(64) DEFAULT NULL,
  `work_address` VARCHAR(255) DEFAULT NULL,
  `industry_category` VARCHAR(128) DEFAULT NULL,
  `skill_requirement` TEXT DEFAULT NULL,
  `publish_date` DATE NOT NULL,
  `salary_raw` VARCHAR(64) DEFAULT NULL,
  `salary_std` DECIMAL(10,2) DEFAULT NULL,
  `job_text` TEXT DEFAULT NULL,
  `education_requirement` VARCHAR(64) DEFAULT NULL,
  `work_experience` VARCHAR(64) DEFAULT NULL,
  `age_requirement` VARCHAR(64) DEFAULT NULL,
  `language_requirement` VARCHAR(128) DEFAULT NULL,
  `job_type` VARCHAR(64) DEFAULT NULL,
  `major_requirement` VARCHAR(128) DEFAULT NULL,
  `gender_requirement` VARCHAR(32) DEFAULT NULL,
  `recruitment_req` TEXT DEFAULT NULL,
  `benefits` VARCHAR(500) DEFAULT NULL,
  `contact_name` VARCHAR(64) DEFAULT NULL,
  `contact_phone` VARCHAR(32) DEFAULT NULL,
  `job_status` VARCHAR(32) DEFAULT NULL,
  `job_tags` VARCHAR(500) DEFAULT NULL,
  `department` VARCHAR(128) DEFAULT NULL,
  `subordinate_count` VARCHAR(64) DEFAULT NULL,
  `related_company_name` VARCHAR(255) DEFAULT NULL,
  `hr_agency_info` VARCHAR(500) DEFAULT NULL,
  `hr_agency_cert` VARCHAR(255) DEFAULT NULL,
  `agency_relation_cert` VARCHAR(255) DEFAULT NULL,
  `discard_flag` TINYINT(1) NOT NULL DEFAULT 0,
  `duplicate_flag` TINYINT(1) NOT NULL DEFAULT 0,
  `duplicate_of_id` BIGINT UNSIGNED DEFAULT NULL,
  `job_family` VARCHAR(16) DEFAULT NULL,
  `ai_collab_flag` TINYINT(1) NOT NULL DEFAULT 0,
  `ai_collab_type` VARCHAR(16) DEFAULT NULL,
  `labeling_status` VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  `source_channel` VARCHAR(64) DEFAULT NULL,
  `collected_at` DATETIME DEFAULT NULL,
  `source_url` VARCHAR(1000) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_jr_stats` (`discard_flag`, `duplicate_flag`, `labeling_status`, `job_family`, `publish_date`),
  KEY `idx_jr_publish` (`publish_date`),
  KEY `idx_jr_region` (`province`, `work_city`),
  KEY `idx_jr_industry` (`industry_category`),
  KEY `idx_jr_company_name` (`company_name`),
  KEY `idx_jr_job_name` (`job_name`),
  KEY `idx_jr_company_first` (`company_name`, `collected_at`, `discard_flag`, `duplicate_flag`, `labeling_status`),
  KEY `idx_jr_collected` (`collected_at`, `company_name`, `discard_flag`, `duplicate_flag`, `labeling_status`),
  KEY `idx_jr_task` (`task_id`, `collected_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `company` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `company_name` VARCHAR(255) NOT NULL,
  `soft_digital_cloud_flag` TINYINT(1) NOT NULL DEFAULT 0,
  `industry` VARCHAR(128) DEFAULT NULL,
  `company_intro` TEXT DEFAULT NULL,
  `company_scale` VARCHAR(64) DEFAULT NULL,
  `company_address` VARCHAR(255) DEFAULT NULL,
  `city` VARCHAR(64) DEFAULT NULL,
  `first_task_id` BIGINT UNSIGNED DEFAULT NULL,
  `last_seen_at` DATETIME DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_company_company_name` (`company_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `job_tag` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `job_id` BIGINT UNSIGNED NOT NULL,
  `tag_name` VARCHAR(128) NOT NULL,
  `tag_type` VARCHAR(16) NOT NULL,
  `tag_source` VARCHAR(16) NOT NULL,
  `evidence_text` VARCHAR(500) DEFAULT NULL,
  `ai_signal` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_jt_job` (`job_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `std_skill_tag` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `tag_code` VARCHAR(32) NOT NULL,
  `tag_name` VARCHAR(128) NOT NULL,
  `tag_type` VARCHAR(16) NOT NULL,
  `category` VARCHAR(64) NOT NULL,
  `status` VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_std_skill_tag_tag_code` (`tag_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `tag_mapping` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `job_tag_id` BIGINT UNSIGNED NOT NULL,
  `std_tag_id` BIGINT UNSIGNED DEFAULT NULL,
  `map_status` VARCHAR(16) NOT NULL,
  `map_method` VARCHAR(16) NOT NULL,
  `corrected_by` VARCHAR(64) DEFAULT NULL,
  `corrected_at` DATETIME DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_tm_jobtag` (`job_tag_id`, `map_status`),
  KEY `idx_tm_std` (`std_tag_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `stat_tag_first_seen` (
  `std_tag_id` BIGINT UNSIGNED NOT NULL,
  `province` VARCHAR(64) NOT NULL,
  `work_city` VARCHAR(64) NOT NULL,
  `industry_category` VARCHAR(128) NOT NULL DEFAULT '',
  `job_family` VARCHAR(16) NOT NULL DEFAULT '',
  `first_publish_date` DATE NOT NULL,
  PRIMARY KEY (`std_tag_id`, `province`, `work_city`, `industry_category`, `job_family`),
  KEY `idx_first_seen_dims` (`province`, `work_city`, `industry_category`, `job_family`, `std_tag_id`, `first_publish_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `tag_change_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `change_type` VARCHAR(16) NOT NULL,
  `tag_id` BIGINT UNSIGNED DEFAULT NULL,
  `merged_from_tag_id` BIGINT UNSIGNED DEFAULT NULL,
  `merged_to_tag_id` BIGINT UNSIGNED DEFAULT NULL,
  `payload_json` JSON DEFAULT NULL,
  `item_status` VARCHAR(16) DEFAULT NULL,
  `operator` VARCHAR(64) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `adjustment_suggestion` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `suggestion_code` VARCHAR(32) NOT NULL,
  `suggestion_type` VARCHAR(16) NOT NULL,
  `priority` VARCHAR(16) NOT NULL,
  `description` TEXT NOT NULL,
  `data_tags_json` JSON DEFAULT NULL,
  `evidence_source` VARCHAR(500) DEFAULT NULL,
  `confidence_pct` DECIMAL(5,2) DEFAULT NULL,
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  `target_course_system_key` VARCHAR(255) DEFAULT NULL,
  `responsible_org` VARCHAR(128) DEFAULT NULL,
  `target_grade` VARCHAR(64) DEFAULT NULL,
  `impact_scope` VARCHAR(500) DEFAULT NULL,
  `source_type` VARCHAR(16) NOT NULL DEFAULT 'MANUAL',
  `version` INT NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_adjustment_suggestion_suggestion_code` (`suggestion_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `adjustment_window` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `window_name` VARCHAR(128) NOT NULL,
  `start_date` DATE NOT NULL,
  `end_date` DATE NOT NULL,
  `current_stage` VARCHAR(32) DEFAULT NULL,
  `review_stages_json` JSON DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `report` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `report_code` VARCHAR(32) NOT NULL,
  `report_name` VARCHAR(255) NOT NULL,
  `format` VARCHAR(16) NOT NULL,
  `file_size` BIGINT DEFAULT NULL,
  `report_status` VARCHAR(16) NOT NULL,
  `version_tag` VARCHAR(16) NOT NULL,
  `summary` TEXT DEFAULT NULL,
  `cover_period` VARCHAR(64) DEFAULT NULL,
  `page_count` INT DEFAULT NULL,
  `object_key` VARCHAR(255) DEFAULT NULL,
  `review_progress_json` JSON DEFAULT NULL,
  `review_opinions_json` JSON DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_report_report_code` (`report_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `report_suggestion` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `report_id` BIGINT UNSIGNED NOT NULL,
  `suggestion_id` BIGINT UNSIGNED NOT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_report_suggestion` (`report_id`, `suggestion_id`),
  KEY `idx_report_suggestion_suggestion` (`suggestion_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `achievement_ledger` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `item_kind` VARCHAR(16) NOT NULL DEFAULT 'ACHIEVEMENT',
  `year` SMALLINT NOT NULL,
  `category` VARCHAR(32) DEFAULT NULL,
  `achievement_name` VARCHAR(255) DEFAULT NULL,
  `yearly_completed` INT DEFAULT NULL,
  `cumulative` INT DEFAULT NULL,
  `responsible_org` VARCHAR(128) DEFAULT NULL,
  `progress_pct` DECIMAL(5,2) DEFAULT NULL,
  `ach_status` VARCHAR(16) DEFAULT NULL,
  `conclusion_text` VARCHAR(500) DEFAULT NULL,
  `support_metric` VARCHAR(255) DEFAULT NULL,
  `jump_ref` VARCHAR(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `collect_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `task_name` VARCHAR(128) NOT NULL,
  `source_channel` VARCHAR(64) NOT NULL,
  `source_type` VARCHAR(16) NOT NULL,
  `target_url` VARCHAR(1000) DEFAULT NULL,
  `frequency` VARCHAR(16) NOT NULL,
  `incremental` TINYINT(1) NOT NULL DEFAULT 1,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `created_by` VARCHAR(64) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `clean_rule` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `rule_code` VARCHAR(32) DEFAULT NULL,
  `rule_name` VARCHAR(64) NOT NULL,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `params` JSON DEFAULT NULL,
  `updated_by` VARCHAR(64) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `quality_process_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `import_task_code` VARCHAR(32) NOT NULL,
  `issue_type` VARCHAR(32) NOT NULL,
  `ref_job_id` BIGINT UNSIGNED DEFAULT NULL,
  `payload_json` JSON DEFAULT NULL,
  `record_count` INT NOT NULL,
  `action` VARCHAR(64) NOT NULL,
  `rule_code` VARCHAR(32) DEFAULT NULL,
  `handled_by` VARCHAR(64) NOT NULL,
  `handled_at` DATETIME NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `target_company` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `company_name` VARCHAR(255) NOT NULL,
  `source_file` VARCHAR(255) DEFAULT NULL,
  `imported_at` DATETIME NOT NULL,
  `imported_by` VARCHAR(64) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_target_company_company_name` (`company_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `prediction_result` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `model_type` VARCHAR(24) NOT NULL,
  `model_version` VARCHAR(32) NOT NULL,
  `period_type` VARCHAR(16) NOT NULL,
  `target_period` VARCHAR(16) NOT NULL,
  `region` VARCHAR(64) DEFAULT NULL,
  `industry` VARCHAR(128) DEFAULT NULL,
  `job_family` VARCHAR(32) DEFAULT NULL,
  `predicted_value` DECIMAL(12,2) NOT NULL,
  `trend_direction` VARCHAR(8) NOT NULL,
  `growth_hint` VARCHAR(255) DEFAULT NULL,
  `mape` DECIMAL(5,2) NOT NULL,
  `sample_periods` SMALLINT NOT NULL,
  `generated_at` DATETIME NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

USE `curriculum_db`;
CREATE TABLE IF NOT EXISTS `course_system` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `major_name` VARCHAR(128) NOT NULL,
  `academic_year` VARCHAR(16) NOT NULL,
  `version_no` VARCHAR(16) NOT NULL,
  `remark` VARCHAR(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `course` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `course_system_id` BIGINT UNSIGNED NOT NULL,
  `course_name` VARCHAR(128) NOT NULL,
  `course_code` VARCHAR(64) NOT NULL,
  `catalog` VARCHAR(32) NOT NULL,
  `semester` VARCHAR(32) DEFAULT NULL,
  `credits` DECIMAL(3,1) DEFAULT NULL,
  `hours` SMALLINT DEFAULT NULL,
  `owner` VARCHAR(64) DEFAULT NULL,
  `positioning_goal` TEXT DEFAULT NULL,
  `syllabus_json` JSON DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `skill_point` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `course_id` BIGINT UNSIGNED NOT NULL,
  `skill_point_code` VARCHAR(64) NOT NULL,
  `module_name` VARCHAR(128) DEFAULT NULL,
  `point_name` VARCHAR(128) NOT NULL,
  `ability_goal` VARCHAR(500) DEFAULT NULL,
  `bloom_level` VARCHAR(16) DEFAULT NULL,
  `added_version` VARCHAR(32) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `tag_sync` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `tag_kind` VARCHAR(16) NOT NULL,
  `source_tag_ref` VARCHAR(128) NOT NULL,
  `tag_code` VARCHAR(32) DEFAULT NULL,
  `tag_name` VARCHAR(128) NOT NULL,
  `tag_type` VARCHAR(16) NOT NULL,
  `synced_at` DATETIME NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `skill_point_tag_link` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `skill_point_id` BIGINT UNSIGNED DEFAULT NULL,
  `tag_sync_id` BIGINT UNSIGNED DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_skill_point_tag` (`skill_point_id`,`tag_sync_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `course_update_task` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `course_id` BIGINT UNSIGNED NOT NULL,
  `update_type` VARCHAR(32) NOT NULL,
  `due_date` DATE DEFAULT NULL,
  `description` VARCHAR(500) NOT NULL,
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_cut_course` (`course_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `course_change_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `ref_type` VARCHAR(16) NOT NULL,
  `ref_id` BIGINT UNSIGNED NOT NULL,
  `change_type` VARCHAR(32) NOT NULL,
  `change_summary` VARCHAR(500) DEFAULT NULL,
  `operator` VARCHAR(64) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `update_hint` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `std_tag_ref` VARCHAR(128) DEFAULT NULL,
  `skill_name` VARCHAR(128) NOT NULL,
  `growth_rate` DECIMAL(5,2) DEFAULT NULL,
  `course_coverage` VARCHAR(32) DEFAULT NULL,
  `suggestion_text` VARCHAR(500) DEFAULT NULL,
  `is_pending_update` TINYINT(1) NOT NULL DEFAULT 0,
  `high_priority_flag` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `course_attachment` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `course_id` BIGINT UNSIGNED NOT NULL,
  `original_name` VARCHAR(255) NOT NULL,
  `stored_name` VARCHAR(255) NOT NULL,
  `stored_path` VARCHAR(1000) NOT NULL,
  `file_size` BIGINT UNSIGNED NOT NULL,
  `uploaded_at` DATETIME NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_attachment_course` (`course_id`,`uploaded_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 人才供给演示数据（2026-12-08 用户裁决：分析页人才供需比演示口径，仅用于本地联调/演示）
CREATE TABLE IF NOT EXISTS `data_db`.`talent_supply_demo` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `stat_month` DATE NOT NULL COMMENT '统计月份（当月 1 日）',
  `supply_count` INT NOT NULL COMMENT '当月人才供给人数（演示数据）',
  `source_note` VARCHAR(100) NOT NULL DEFAULT '演示数据',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_talent_supply_month` (`stat_month`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人才供给演示数据（月度）';


