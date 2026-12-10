-- 仅限本地开发库执行：禁止在生产数据库执行本脚本。
-- 账号：superadmin / 123456（弱口令，仅供本地联调）；密码哈希与现有 admin 账号同源（BCrypt）。
-- 生产管理员账号须另行创建，并在首次登录后立即修改口令。
-- 幂等：按 account_name 判重，重复执行不会产生重复账号。
USE `user_db`;

INSERT INTO `sys_account` (`account_name`, `name`, `employee_no`, `department`, `city`,
  `role_code`, `data_scope`, `permission_note`, `status`, `password_hash`)
SELECT 'superadmin', '超级管理员', 'SUPER-001', '计算机与软件学院', '南京',
  'SUPER_ADMIN', 'ALL', '开发环境超级管理员（全部权限）', 'ACTIVE',
  '$2b$10$TvjS.UYwF8qsKomKzgZsWOIJTCRb6BrZbZKv5ry5zafq5.a6W6Y.a'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_account` WHERE `account_name` = 'superadmin');
