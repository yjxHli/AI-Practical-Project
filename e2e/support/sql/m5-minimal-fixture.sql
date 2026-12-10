-- M5 分组最小夹具：产业标签仅保留 E2ECovered / E2EGrow，覆盖率分母固定为 2
-- 破坏性：仅当 E2E_ALLOW_DESTRUCTIVE=1 时由 e2e/support/global-setup.ts 执行
-- 来源：logs/e2e-run/20261207-092240/m5-fixture.sql（历史逐条执行夹具），改为可重复执行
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

INSERT INTO data_db.company (company_name, soft_digital_cloud_flag, industry, city, last_seen_at)
VALUES ('E2E课程夹具公司', 0, '软件和信息技术', '南京', NOW())
ON DUPLICATE KEY UPDATE industry = VALUES(industry), city = VALUES(city);
SET @cid = (SELECT id FROM data_db.company WHERE company_name = 'E2E课程夹具公司');

INSERT INTO data_db.job_record
(company_id, company_name, job_name, work_city, province, industry_category,
 skill_requirement, publish_date, salary_std, job_text, duplicate_flag, discard_flag,
 ai_collab_flag, labeling_status, job_family)
VALUES
(@cid, 'E2E课程夹具公司', 'Java开发工程师A', '南京', '江苏省', '软件和信息技术',
 'Java,SQL', '2026-08-15', 15000, 'Java 开发', 0, 0, 0, 'COMPLETED', 'SOFTWARE_RD');
SET @j1 = LAST_INSERT_ID();
INSERT INTO data_db.job_record
(company_id, company_name, job_name, work_city, province, industry_category,
 skill_requirement, publish_date, salary_std, job_text, duplicate_flag, discard_flag,
 ai_collab_flag, labeling_status, job_family)
VALUES
(@cid, 'E2E课程夹具公司', 'Java开发工程师B', '南京', '江苏省', '软件和信息技术',
 'Java,SQL', '2026-08-15', 15000, 'Java 开发', 0, 0, 0, 'COMPLETED', 'SOFTWARE_RD');
SET @j2 = LAST_INSERT_ID();
INSERT INTO data_db.job_record
(company_id, company_name, job_name, work_city, province, industry_category,
 skill_requirement, publish_date, salary_std, job_text, duplicate_flag, discard_flag,
 ai_collab_flag, labeling_status, job_family)
VALUES
(@cid, 'E2E课程夹具公司', 'Java开发工程师C', '南京', '江苏省', '软件和信息技术',
 'Java,SQL', '2025-08-15', 14000, 'Java 开发', 0, 0, 0, 'COMPLETED', 'SOFTWARE_RD');
SET @j3 = LAST_INSERT_ID();

INSERT INTO data_db.job_tag (job_id, tag_name, tag_type, tag_source, evidence_text, ai_signal)
VALUES
(@j1, 'E2ECovered', '技能', 'IMPORTED', '本期岗位要求', 0),
(@j2, 'E2ECovered', '技能', 'IMPORTED', '本期岗位要求', 0),
(@j3, 'E2ECovered', '技能', 'IMPORTED', '上期岗位要求', 0),
(@j1, 'E2EGrow', '技能', 'IMPORTED', '本期岗位要求', 0),
(@j2, 'E2EGrow', '技能', 'IMPORTED', '本期岗位要求', 0),
(@j3, 'E2EGrow', '技能', 'IMPORTED', '上期岗位要求', 0);

SET FOREIGN_KEY_CHECKS = 0;
DELETE FROM curriculum_db.skill_point_tag_link;
DELETE FROM curriculum_db.skill_point;
DELETE FROM curriculum_db.course_attachment;
DELETE FROM curriculum_db.course_change_log;
DELETE FROM curriculum_db.course;
DELETE FROM curriculum_db.course_system;
DELETE FROM curriculum_db.tag_sync;
DELETE FROM curriculum_db.update_hint;
DELETE FROM curriculum_db.course_update_task;
SET FOREIGN_KEY_CHECKS = 1;
