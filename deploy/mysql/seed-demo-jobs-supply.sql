-- 演示岗位与人才供给数据（2025-01～2026-12，每月 3 条岗位 + 月度供给）。
-- 用途：本地联调/演示时填充看板与分析页的月度、季度、年度图表与人才供需比（2026-12-08 用户裁决）。
-- 可重复执行：先清理 source_channel='演示数据' 的岗位及其标签/映射与企业，再重新生成。
USE `data_db`;

DELETE tm FROM `tag_mapping` tm
  JOIN `job_tag` jt ON jt.id = tm.job_tag_id
  JOIN `job_record` jr ON jr.id = jt.job_id
 WHERE jr.source_channel = '演示数据';
DELETE jt FROM `job_tag` jt
  JOIN `job_record` jr ON jr.id = jt.job_id
 WHERE jr.source_channel = '演示数据';
DELETE FROM `job_record` WHERE source_channel = '演示数据';
DELETE FROM `company` WHERE company_name LIKE '演示企业-%';

DROP PROCEDURE IF EXISTS `seed_demo_jobs`;
DELIMITER $$
CREATE PROCEDURE `seed_demo_jobs`()
BEGIN
  DECLARE m INT DEFAULT 0;
  DECLARE i INT DEFAULT 0;
  DECLARE month_start DATE;
  DECLARE cid BIGINT;
  DECLARE jid BIGINT;

  WHILE m < 24 DO
    SET month_start = DATE_ADD('2025-01-01', INTERVAL m MONTH);
    INSERT INTO `company` (`company_name`, `industry`, `city`)
    VALUES (CONCAT('演示企业-', DATE_FORMAT(month_start, '%Y%m')), '软件和信息技术',
            ELT((m % 5) + 1, '南京', '苏州', '杭州', '上海', '合肥'));
    SET cid = LAST_INSERT_ID();

    SET i = 0;
    WHILE i < 3 DO
      INSERT INTO `job_record` (
        `task_id`, `company_id`, `company_name`, `job_name`, `work_city`, `province`,
        `industry_category`, `publish_date`, `salary_raw`, `salary_std`, `job_text`,
        `skill_requirement`, `education_requirement`, `work_experience`,
        `discard_flag`, `duplicate_flag`, `job_family`, `ai_collab_flag`, `ai_collab_type`,
        `labeling_status`, `source_channel`, `collected_at`
      ) VALUES (
        NULL, cid, CONCAT('演示企业-', DATE_FORMAT(month_start, '%Y%m')),
        ELT(i + 1, 'Java后端开发工程师', '数据分析师', 'AI 应用开发工程师',
                   'AI 辅助测试工程师', '前端开发工程师', '运维开发工程师'),
        ELT((m + i) % 5 + 1, '南京', '苏州', '杭州', '上海', '合肥'),
        ELT((m + i) % 5 + 1, '江苏省', '江苏省', '浙江省', '上海市', '安徽省'),
        '软件和信息技术',
        DATE_ADD(month_start, INTERVAL (i * 7 + (m % 9)) DAY),
        ELT(i + 1, '18K-28K', '15K-24K', '30K-50K', '18K-28K', '16K-26K', '20K-30K'),
        ELT(i + 1, 18000, 15000, 30000, 18000, 16000, 20000) + (m % 6) * 500,
        '演示岗位：负责业务系统的设计、开发、测试与维护，参与需求评审与团队协作。',
        ELT(i + 1, 'Java,Spring Boot,MySQL', 'SQL,Python,数据治理',
                   'Python,机器学习,RAG', '自动化测试,Python,CI/CD',
                   'HTML/CSS,Vue.js,Git', 'Linux,Kubernetes,Docker'),
        '本科', '3-5年', 0, 0,
        ELT(i + 1, 'SOFTWARE_RD', 'DATA_AI', 'DATA_AI', 'TEST_OPS',
                   'SOFTWARE_RD', 'TEST_OPS'),
        CASE WHEN i IN (2, 3) THEN 1 ELSE 0 END,
        CASE WHEN i = 2 THEN 'AI_APP_DEV' WHEN i = 3 THEN 'AI_TEST_OPS' ELSE NULL END,
        'COMPLETED', '演示数据', NOW()
      );
      SET jid = LAST_INSERT_ID();

      INSERT INTO `job_tag` (`job_id`, `tag_name`, `tag_type`, `tag_source`)
      SELECT jid, t.tag_name, '技能', 'EXTRACTED' FROM (
        SELECT ELT(i + 1, 'Java', 'SQL', 'Python', '自动化测试', 'HTML/CSS', 'Linux') AS tag_name
        UNION ALL
        SELECT ELT(i + 1, 'Spring Boot', 'Python', '机器学习', 'Python', 'Vue.js', 'Kubernetes')
        UNION ALL
        SELECT ELT(i + 1, 'MySQL', '数据治理', 'RAG', 'CI/CD', 'Git', 'Docker')
      ) t;

      INSERT INTO `tag_mapping` (`job_tag_id`, `std_tag_id`, `map_status`, `map_method`)
      SELECT jt.id, st.id, 'MAPPED', 'DEMO'
        FROM `job_tag` jt
        JOIN `std_skill_tag` st
          ON st.tag_name = jt.tag_name AND st.status = 'ACTIVE'
         AND st.id = (SELECT MIN(s2.id) FROM `std_skill_tag` s2
                       WHERE s2.tag_name = jt.tag_name AND s2.status = 'ACTIVE')
       WHERE jt.job_id = jid;

      SET i = i + 1;
    END WHILE;
    SET m = m + 1;
  END WHILE;
END$$
DELIMITER ;

CALL `seed_demo_jobs`();
DROP PROCEDURE `seed_demo_jobs`;

-- 月度供给：按当月有效岗位需求量反推（目标供需比 1.8～2.8 之间波动），用于演示。
INSERT INTO `talent_supply_demo` (`stat_month`, `supply_count`)
SELECT d.month_start,
       GREATEST(1, ROUND(d.demand / (1.8 + (MONTH(d.month_start) % 6) * 0.2)))
  FROM (
    SELECT DATE_FORMAT(publish_date, '%Y-%m-01') AS month_start, COUNT(*) AS demand
      FROM `job_record`
     WHERE discard_flag = 0 AND duplicate_flag = 0
       AND publish_date >= '2025-01-01' AND publish_date < '2027-01-01'
     GROUP BY DATE_FORMAT(publish_date, '%Y-%m-01')
  ) d
ON DUPLICATE KEY UPDATE supply_count = VALUES(supply_count);
