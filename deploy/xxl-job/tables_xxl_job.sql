-- XXL-Job 2.4.1 管理端建表脚本（按官方 tables_xxl_job.sql 结构整理，供本机部署使用）
CREATE DATABASE IF NOT EXISTS `xxl_job` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `xxl_job`;

CREATE TABLE IF NOT EXISTS `xxl_job_info` (
  `id` INT NOT NULL AUTO_INCREMENT,
  `job_group` INT NOT NULL COMMENT '执行器主键ID',
  `job_desc` VARCHAR(255) NOT NULL,
  `add_time` DATETIME DEFAULT NULL,
  `update_time` DATETIME DEFAULT NULL,
  `author` VARCHAR(64) DEFAULT NULL COMMENT '作者',
  `alarm_email` VARCHAR(255) DEFAULT NULL COMMENT '报警邮件',
  `schedule_type` VARCHAR(50) NOT NULL DEFAULT 'NONE' COMMENT '调度类型',
  `schedule_conf` VARCHAR(128) DEFAULT NULL COMMENT '调度配置',
  `misfire_strategy` VARCHAR(50) NOT NULL DEFAULT 'DO_NOTHING' COMMENT '调度过期策略',
  `executor_route_strategy` VARCHAR(50) DEFAULT NULL COMMENT '执行器路由策略',
  `executor_handler` VARCHAR(255) DEFAULT NULL COMMENT '执行器任务handler',
  `executor_param` VARCHAR(512) DEFAULT NULL COMMENT '执行器任务参数',
  `executor_block_strategy` VARCHAR(50) DEFAULT NULL COMMENT '阻塞处理策略',
  `executor_timeout` INT NOT NULL DEFAULT '0' COMMENT '任务执行超时时间（秒）',
  `executor_fail_retry_count` INT NOT NULL DEFAULT '0' COMMENT '失败重试次数',
  `glue_type` VARCHAR(50) NOT NULL COMMENT 'GLUE类型',
  `glue_source` MEDIUMTEXT COMMENT 'GLUE源代码',
  `glue_remark` VARCHAR(128) DEFAULT NULL COMMENT 'GLUE备注',
  `glue_updatetime` DATETIME DEFAULT NULL COMMENT 'GLUE更新时间',
  `child_jobid` VARCHAR(255) DEFAULT NULL COMMENT '子任务ID',
  `trigger_status` TINYINT NOT NULL DEFAULT '0' COMMENT '调度状态：0-停止，1-运行',
  `trigger_last_time` BIGINT NOT NULL DEFAULT '0' COMMENT '上次调度时间',
  `trigger_next_time` BIGINT NOT NULL DEFAULT '0' COMMENT '下次调度时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `xxl_job_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `job_group` INT NOT NULL COMMENT '执行器主键ID',
  `job_id` INT NOT NULL COMMENT '任务ID',
  `executor_address` VARCHAR(255) DEFAULT NULL COMMENT '执行器地址',
  `executor_handler` VARCHAR(255) DEFAULT NULL COMMENT '执行器任务handler',
  `executor_param` VARCHAR(512) DEFAULT NULL COMMENT '执行器任务参数',
  `executor_sharding_param` VARCHAR(20) DEFAULT NULL COMMENT '执行器分片参数',
  `executor_fail_retry_count` INT NOT NULL DEFAULT '0' COMMENT '失败重试次数',
  `trigger_time` DATETIME DEFAULT NULL COMMENT '调度时间',
  `trigger_code` INT NOT NULL COMMENT '调度结果',
  `trigger_msg` TEXT COMMENT '调度日志',
  `handle_time` DATETIME DEFAULT NULL COMMENT '执行时间',
  `handle_code` INT NOT NULL COMMENT '执行状态',
  `handle_msg` TEXT COMMENT '执行日志',
  `alarm_status` TINYINT NOT NULL DEFAULT '0' COMMENT '告警状态',
  PRIMARY KEY (`id`),
  KEY `I_trigger_time` (`trigger_time`),
  KEY `I_handle_code` (`handle_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `xxl_job_log_report` (
  `id` INT NOT NULL AUTO_INCREMENT,
  `trigger_day` DATETIME DEFAULT NULL COMMENT '调度时间',
  `running_count` INT NOT NULL DEFAULT '0' COMMENT '运行中数量',
  `suc_count` INT NOT NULL DEFAULT '0' COMMENT '成功数量',
  `fail_count` INT NOT NULL DEFAULT '0' COMMENT '失败数量',
  `update_time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `i_trigger_day` (`trigger_day`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `xxl_job_logglue` (
  `id` INT NOT NULL AUTO_INCREMENT,
  `job_id` INT NOT NULL COMMENT '任务ID',
  `glue_type` VARCHAR(50) DEFAULT NULL COMMENT 'GLUE类型',
  `glue_source` MEDIUMTEXT COMMENT 'GLUE源代码',
  `glue_remark` VARCHAR(128) NOT NULL COMMENT 'GLUE备注',
  `add_time` DATETIME DEFAULT NULL,
  `update_time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `xxl_job_registry` (
  `id` INT NOT NULL AUTO_INCREMENT,
  `registry_group` VARCHAR(50) NOT NULL,
  `registry_key` VARCHAR(255) NOT NULL,
  `registry_value` VARCHAR(255) NOT NULL,
  `update_time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `i_g_k_v` (`registry_group`, `registry_key`, `registry_value`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `xxl_job_group` (
  `id` INT NOT NULL AUTO_INCREMENT,
  `app_name` VARCHAR(64) NOT NULL COMMENT '执行器AppName',
  `title` VARCHAR(12) NOT NULL COMMENT '执行器名称',
  `address_type` TINYINT NOT NULL DEFAULT '0' COMMENT '地址类型：0-自动注册，1-手动录入',
  `address_list` TEXT COMMENT '执行器地址列表',
  `update_time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `xxl_job_user` (
  `id` INT NOT NULL AUTO_INCREMENT,
  `username` VARCHAR(50) NOT NULL COMMENT '账号',
  `password` VARCHAR(50) NOT NULL COMMENT '密码',
  `role` TINYINT NOT NULL COMMENT '角色：0-普通用户，1-管理员',
  `permission` VARCHAR(255) DEFAULT NULL COMMENT '权限',
  PRIMARY KEY (`id`),
  UNIQUE KEY `i_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `xxl_job_lock` (
  `lock_name` VARCHAR(50) NOT NULL COMMENT '锁名称',
  PRIMARY KEY (`lock_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO `xxl_job_group` (`app_name`, `title`, `address_type`, `address_list`, `update_time`)
SELECT 'data-service', 'data-service', 0, NULL, NOW()
WHERE NOT EXISTS (SELECT 1 FROM `xxl_job_group` WHERE `app_name` = 'data-service');

-- 上游默认管理员账号 admin/123456：仅用于本地开发，部署后必须立即修改密码
INSERT INTO `xxl_job_user` (`username`, `password`, `role`, `permission`)
SELECT 'admin', 'e10adc3949ba59abbe56e057f20f883e', 1, NULL
WHERE NOT EXISTS (SELECT 1 FROM `xxl_job_user` WHERE `username` = 'admin');

INSERT INTO `xxl_job_lock` (`lock_name`)
SELECT 'schedule_lock'
WHERE NOT EXISTS (SELECT 1 FROM `xxl_job_lock` WHERE `lock_name` = 'schedule_lock');
