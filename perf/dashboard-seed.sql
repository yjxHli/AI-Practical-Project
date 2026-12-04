-- T176 看板压测基线数据（合成数据，压测后清理）
-- 规模：job_record 1,240,000；job_tag / tag_mapping 各 2,480,000；company 5,000；std_skill_tag 200
SET NAMES utf8mb4;
USE data_db;
SET autocommit = 0;
SET unique_checks = 0;
SET foreign_key_checks = 0;

CREATE TEMPORARY TABLE seq (n INT NOT NULL PRIMARY KEY);
INSERT INTO seq (n)
SELECT x FROM (
  SELECT d0.n + d1.n*10 + d2.n*100 + d3.n*1000 + d4.n*10000 + d5.n*100000 + d6.n*1000000 + 1 AS x
  FROM (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
        UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d0,
       (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
        UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d1,
       (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
        UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d2,
       (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
        UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d3,
       (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
        UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d4,
       (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
        UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d5,
       (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
        UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9) d6
) t WHERE x <= 2480000;

INSERT INTO company (id, company_name, soft_digital_cloud_flag, industry, city, last_seen_at, created_at, updated_at)
SELECT n,
       CONCAT('压测企业-', LPAD(n, 5, '0')),
       n % 2,
       CONCAT('行业-', LPAD(n % 10, 2, '0')),
       ELT((n % 8) + 1, '上海', '南京', '杭州', '合肥', '苏州', '宁波', '芜湖', '浦东'),
       NOW(), NOW(), NOW()
FROM seq WHERE n <= 5000;

INSERT INTO std_skill_tag (id, tag_code, tag_name, tag_type, category, status, created_at, updated_at)
SELECT n,
       CONCAT('ST', LPAD(n, 3, '0')),
       CONCAT('压测技能-', LPAD(n, 3, '0')),
       '技能', '技术', 'ACTIVE', NOW(), NOW()
FROM seq WHERE n <= 200;

INSERT INTO job_record (id, task_id, company_id, company_name, job_name, work_city, province,
                        industry_category, skill_requirement, publish_date, salary_std, job_text,
                        discard_flag, duplicate_flag, job_family, ai_collab_flag, ai_collab_type,
                        labeling_status, source_channel, collected_at)
SELECT n,
       NULL,
       (n % 5000) + 1,
       CONCAT('压测企业-', LPAD((n % 5000) + 1, 5, '0')),
       CONCAT('岗位-', LPAD(n % 200, 3, '0')),
       ELT((n % 8) + 1, '上海', '南京', '杭州', '合肥', '苏州', '宁波', '芜湖', '浦东'),
       ELT((n % 8) + 1, '上海', '江苏', '浙江', '安徽', '江苏', '浙江', '安徽', '上海'),
       CONCAT('行业-', LPAD(n % 10, 2, '0')),
       CONCAT('技能要求', n % 200),
       DATE_ADD('2023-01-01', INTERVAL (n * 1428 DIV 1240000) DAY),
       8000 + (n % 320) * 100,
       CONCAT('压测岗位描述文本-', n),
       IF(n % 50 = 0, 1, 0),
       IF(n % 20 = 0, 1, 0),
       IF(n % 10 = 0, NULL, ELT((n % 3) + 1, 'SOFTWARE_RD', 'DATA_AI', 'TEST_OPS')),
       IF(n % 10 <> 0 AND n % 3 = 0, 1, 0),
       IF(n % 10 <> 0 AND n % 3 = 0, IF(n % 2 = 0, 'AI_APP_DEV', 'AI_TEST_OPS'), NULL),
       IF(n % 10 = 0, 'PENDING', 'COMPLETED'),
       'CnOpenData-A',
       TIMESTAMP(DATE_ADD('2023-01-01', INTERVAL (n * 1428 DIV 1240000) DAY), '09:00:00')
FROM seq WHERE n <= 1240000;

INSERT INTO job_tag (id, job_id, tag_name, tag_type, tag_source, created_at, updated_at)
SELECT n,
       ((n - 1) DIV 2) + 1,
       CONCAT('压测技能-', LPAD((n % 200) + 1, 3, '0')),
       '技能',
       IF(n % 2 = 0, 'EXTRACTED', 'AI'),
       NOW(), NOW()
FROM seq WHERE n <= 2480000;

INSERT INTO tag_mapping (id, job_tag_id, std_tag_id, map_status, map_method, created_at, updated_at)
SELECT n,
       n,
       (n % 200) + 1,
       'MAPPED',
       'AI',
       NOW(), NOW()
FROM seq WHERE n <= 2480000;

COMMIT;

-- 生产级查询索引（T176 索引调优）
CREATE INDEX idx_jr_stats ON job_record (discard_flag, duplicate_flag, labeling_status, job_family, publish_date);
CREATE INDEX idx_jr_publish ON job_record (publish_date);
CREATE INDEX idx_jr_region ON job_record (province, work_city);
CREATE INDEX idx_jr_industry ON job_record (industry_category);
CREATE INDEX idx_jr_company_name ON job_record (company_name);
CREATE INDEX idx_jr_job_name ON job_record (job_name);
CREATE INDEX idx_jr_company_first ON job_record (company_name, collected_at, discard_flag, duplicate_flag, labeling_status);
CREATE INDEX idx_jr_collected ON job_record (collected_at, company_name, discard_flag, duplicate_flag, labeling_status);
CREATE INDEX idx_jr_task ON job_record (task_id, collected_at);
CREATE INDEX idx_jt_job ON job_tag (job_id);
CREATE INDEX idx_tm_jobtag ON tag_mapping (job_tag_id, map_status);
CREATE INDEX idx_tm_std ON tag_mapping (std_tag_id);

ANALYZE TABLE job_record, job_tag, tag_mapping, company, std_skill_tag;

-- 压测完成后清理（仅清理本次合成数据；执行前确认这些表无真实业务数据）：
-- TRUNCATE TABLE tag_mapping;
-- TRUNCATE TABLE job_tag;
-- TRUNCATE TABLE job_record;
-- TRUNCATE TABLE company;
-- TRUNCATE TABLE std_skill_tag;

