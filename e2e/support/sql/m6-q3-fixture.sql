-- M6 分组夹具：2026Q3 江苏省岗位与技能共现，支撑分析页四 Tab 与洞察转建议
-- 破坏性：仅当 E2E_ALLOW_DESTRUCTIVE=1 时由 e2e/support/global-setup.ts 执行
-- 清理口径：仅删除 source_channel='E2E-M6' 的夹具数据，不触碰既有岗位
USE data_db;
SET FOREIGN_KEY_CHECKS = 0;
DELETE tm FROM data_db.tag_mapping tm
  JOIN data_db.job_tag jt ON jt.id = tm.job_tag_id
  JOIN data_db.job_record jr ON jr.id = jt.job_id
 WHERE jr.source_channel = 'E2E-M6';
DELETE jt FROM data_db.job_tag jt
  JOIN data_db.job_record jr ON jr.id = jt.job_id
 WHERE jr.source_channel = 'E2E-M6';
DELETE FROM data_db.job_record WHERE source_channel = 'E2E-M6';
SET FOREIGN_KEY_CHECKS = 1;

INSERT INTO data_db.company (company_name, soft_digital_cloud_flag, industry, city, last_seen_at)
VALUES ('E2E-M6公司', 0, '软件和信息技术', '南京', NOW())
ON DUPLICATE KEY UPDATE industry = VALUES(industry), city = VALUES(city);
SET @cid = (SELECT id FROM data_db.company WHERE company_name = 'E2E-M6公司');

INSERT INTO data_db.job_record
(company_id, company_name, job_name, work_city, province, industry_category,
 skill_requirement, publish_date, salary_std, job_text, duplicate_flag, discard_flag,
 ai_collab_flag, labeling_status, job_family, source_channel)
VALUES
(@cid, 'E2E-M6公司', 'Java开发工程师Q3-1', '南京', '江苏省', '软件和信息技术',
 'Java,SQL,MySQL', '2026-08-15', 15000, 'Java 后端开发', 0, 0, 0, 'COMPLETED', 'SOFTWARE_RD', 'E2E-M6'),
(@cid, 'E2E-M6公司', 'Java开发工程师Q3-2', '南京', '江苏省', '软件和信息技术',
 'Java,SQL,MySQL', '2026-08-16', 15500, 'Java 后端开发', 0, 0, 0, 'COMPLETED', 'SOFTWARE_RD', 'E2E-M6'),
(@cid, 'E2E-M6公司', '数据分析师Q3-1', '南京', '江苏省', '软件和信息技术',
 'SQL,Java,MySQL', '2026-08-17', 16000, '数据仓库与报表', 0, 0, 0, 'COMPLETED', 'DATA_AI', 'E2E-M6'),
(@cid, 'E2E-M6公司', '数据分析师Q3-2', '南京', '江苏省', '软件和信息技术',
 'SQL,Java,MySQL', '2026-08-18', 16500, '数据仓库与报表', 0, 0, 0, 'COMPLETED', 'DATA_AI', 'E2E-M6'),
(@cid, 'E2E-M6公司', '测试开发工程师Q3-1', '南京', '江苏省', '软件和信息技术',
 'Java,SQL,MySQL', '2026-08-19', 14500, '自动化测试平台', 0, 0, 0, 'COMPLETED', 'TEST_OPS', 'E2E-M6'),
(@cid, 'E2E-M6公司', '测试开发工程师Q3-2', '南京', '江苏省', '软件和信息技术',
 'Java,SQL,MySQL', '2026-08-20', 14800, '自动化测试平台', 0, 0, 0, 'COMPLETED', 'TEST_OPS', 'E2E-M6'),
(@cid, 'E2E-M6公司', '产品经理Q3-1', '南京', '江苏省', '软件和信息技术',
 'SQL,Java,MySQL', '2026-09-01', 17000, 'B 端产品设计', 0, 0, 0, 'COMPLETED', 'PRODUCT_DESIGN', 'E2E-M6'),
(@cid, 'E2E-M6公司', '产品经理Q3-2', '南京', '江苏省', '软件和信息技术',
 'SQL,Java,MySQL', '2026-09-02', 17500, 'B 端产品设计', 0, 0, 0, 'COMPLETED', 'PRODUCT_DESIGN', 'E2E-M6'),
(@cid, 'E2E-M6公司', '运维工程师Q3-1', '南京', '江苏省', '软件和信息技术',
 'Java,SQL,MySQL', '2026-09-03', 14000, '云平台运维', 0, 0, 0, 'COMPLETED', 'TEST_OPS', 'E2E-M6'),
(@cid, 'E2E-M6公司', '运维工程师Q3-2', '南京', '江苏省', '软件和信息技术',
 'Java,SQL,MySQL', '2026-09-04', 14200, '云平台运维', 0, 0, 0, 'COMPLETED', 'TEST_OPS', 'E2E-M6'),
(@cid, 'E2E-M6公司', '算法工程师Q3-1', '南京', '江苏省', '软件和信息技术',
 'Java,SQL,MySQL', '2026-09-05', 19000, '机器学习平台', 0, 0, 0, 'COMPLETED', 'DATA_AI', 'E2E-M6'),
(@cid, 'E2E-M6公司', '算法工程师Q3-2', '南京', '江苏省', '软件和信息技术',
 'Java,SQL,MySQL', '2026-09-06', 19500, '机器学习平台', 0, 0, 0, 'COMPLETED', 'DATA_AI', 'E2E-M6');

SET @java_id = COALESCE(
  (SELECT id FROM data_db.std_skill_tag WHERE tag_code = 'E2E-JAVA' LIMIT 1),
  (SELECT id FROM data_db.std_skill_tag WHERE tag_name = 'Java' AND status = 'ACTIVE' LIMIT 1));
SET @sql_id = COALESCE(
  (SELECT id FROM data_db.std_skill_tag WHERE tag_code = 'E2E-SQL' LIMIT 1),
  (SELECT id FROM data_db.std_skill_tag WHERE tag_name = 'SQL' AND status = 'ACTIVE' LIMIT 1));
SET @mysql_id = COALESCE(
  (SELECT id FROM data_db.std_skill_tag WHERE tag_code = 'STD-MYSQL' LIMIT 1),
  (SELECT id FROM data_db.std_skill_tag WHERE tag_name = 'MySQL' AND status = 'ACTIVE' LIMIT 1));

INSERT INTO data_db.job_tag (job_id, tag_name, tag_type, tag_source, evidence_text, ai_signal)
SELECT id, 'Java', '技能', 'IMPORTED', '岗位要求 Java', 0 FROM data_db.job_record WHERE source_channel = 'E2E-M6';
INSERT INTO data_db.job_tag (job_id, tag_name, tag_type, tag_source, evidence_text, ai_signal)
SELECT id, 'SQL', '技能', 'IMPORTED', '岗位要求 SQL', 0 FROM data_db.job_record WHERE source_channel = 'E2E-M6';
INSERT INTO data_db.job_tag (job_id, tag_name, tag_type, tag_source, evidence_text, ai_signal)
SELECT id, 'MySQL', '工具', 'IMPORTED', '使用 MySQL', 0 FROM data_db.job_record WHERE source_channel = 'E2E-M6';

INSERT INTO data_db.tag_mapping (job_tag_id, std_tag_id, map_status, map_method)
SELECT jt.id, @java_id, 'MAPPED', 'AUTO'
  FROM data_db.job_tag jt JOIN data_db.job_record jr ON jr.id = jt.job_id
 WHERE jr.source_channel = 'E2E-M6' AND jt.tag_name = 'Java' AND @java_id IS NOT NULL;
INSERT INTO data_db.tag_mapping (job_tag_id, std_tag_id, map_status, map_method)
SELECT jt.id, @sql_id, 'MAPPED', 'AUTO'
  FROM data_db.job_tag jt JOIN data_db.job_record jr ON jr.id = jt.job_id
 WHERE jr.source_channel = 'E2E-M6' AND jt.tag_name = 'SQL' AND @sql_id IS NOT NULL;
INSERT INTO data_db.tag_mapping (job_tag_id, std_tag_id, map_status, map_method)
SELECT jt.id, @mysql_id, 'MAPPED', 'AUTO'
  FROM data_db.job_tag jt JOIN data_db.job_record jr ON jr.id = jt.job_id
 WHERE jr.source_channel = 'E2E-M6' AND jt.tag_name = 'MySQL' AND @mysql_id IS NOT NULL;

INSERT IGNORE INTO data_db.stat_tag_first_seen
(std_tag_id, province, work_city, industry_category, job_family, first_publish_date)
SELECT tm.std_tag_id, '江苏省', '南京', '软件和信息技术', jr.job_family, MIN(jr.publish_date)
  FROM data_db.job_tag jt
  JOIN data_db.tag_mapping tm ON tm.job_tag_id = jt.id
  JOIN data_db.job_record jr ON jr.id = jt.job_id
 WHERE jr.source_channel = 'E2E-M6' AND tm.std_tag_id IS NOT NULL
 GROUP BY tm.std_tag_id, jr.job_family;
