-- 技能标签映射缺口修复（2026-12-03 用户裁决）
-- 1) 扩充标准技能目录 Top 20（按当前岗位抽取标签词频，排除软性要求与非 IT 工具）
-- 2) 把存量 UNMAPPED 岗位标签按名称归一/别名回填映射
-- 3) 修复课程侧 tag_sync(STD).source_tag_ref 与 data_db.std_skill_tag.id 的断链
-- 可重复执行：新增标准标签按 tag_code 幂等，映射仅处理 UNMAPPED 行。

USE `data_db`;

INSERT INTO `std_skill_tag` (`tag_code`, `tag_name`, `tag_type`, `category`, `status`)
VALUES
  ('STD-MYSQL',        'MySQL',         '工具', '数据库',   'ACTIVE'),
  ('STD-JAVA-TOOL',    'Java',          '工具', '编程语言', 'ACTIVE'),
  ('STD-REDIS',        'Redis',         '工具', '缓存',     'ACTIVE'),
  ('STD-HBASE',        'HBase',         '工具', '数据库',   'ACTIVE'),
  ('STD-MONGODB',      'MongoDB',       '工具', '数据库',   'ACTIVE'),
  ('STD-ORACLE',       'Oracle',        '工具', '数据库',   'ACTIVE'),
  ('STD-LINUX',        'Linux',         '工具', '操作系统', 'ACTIVE'),
  ('STD-HTML-CSS',     'HTML/CSS',      '技能', '前端',     'ACTIVE'),
  ('STD-ACTIVEMQ',     'ActiveMQ',      '工具', '中间件',   'ACTIVE'),
  ('STD-KAFKA',        'Kafka',         '工具', '中间件',   'ACTIVE'),
  ('STD-SPRING-BOOT',  'Spring Boot',   '工具', '框架',     'ACTIVE'),
  ('STD-PYTHON',       'Python',        '工具', '编程语言', 'ACTIVE'),
  ('STD-CPP',          'C++',           '技能', '编程语言', 'ACTIVE'),
  ('STD-JQUERY',       'jQuery',        '工具', '前端',     'ACTIVE'),
  ('STD-BOOTSTRAP',    'Bootstrap',     '工具', '前端',     'ACTIVE'),
  ('STD-CASSANDRA',    'Cassandra',     '工具', '数据库',   'ACTIVE'),
  ('STD-HIVE',         'Hive',          '工具', '大数据',   'ACTIVE'),
  ('STD-SPRING',       'Spring',        '工具', '框架',     'ACTIVE'),
  ('STD-SPRING-MVC',   'Spring MVC',    '工具', '框架',     'ACTIVE'),
  ('STD-SPRING-CLOUD', 'Spring Cloud',  '工具', '框架',     'ACTIVE')
ON DUPLICATE KEY UPDATE
  `tag_name` = VALUES(`tag_name`),
  `tag_type` = VALUES(`tag_type`),
  `category` = VALUES(`category`);

-- 按别名回填映射（仅 UNMAPPED；map_method 记为 APPROX，表示名称归一/别名匹配）
UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-MYSQL'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND jt.tag_type = '工具'
  AND LOWER(TRIM(jt.tag_name)) IN ('mysql');

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-JAVA-TOOL'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND jt.tag_type = '工具'
  AND LOWER(TRIM(jt.tag_name)) = 'java';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-REDIS'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED'
  AND (LOWER(TRIM(jt.tag_name)) IN ('redis', 'redis/cluster')
       OR jt.tag_name = '缓存(redis)');

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-HBASE'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) IN ('hbase');

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-MONGODB'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED'
  AND LOWER(TRIM(jt.tag_name)) IN ('mongodb', 'mongodb的使用');

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-ORACLE'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED'
  AND LOWER(TRIM(jt.tag_name)) IN ('oracle', 'oracle数据库');

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-LINUX'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED'
  AND LOWER(TRIM(jt.tag_name)) IN ('linux', 'linux操作系统', 'linux环境以及操作', 'linux系统操作');

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-HTML-CSS'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED'
  AND LOWER(TRIM(jt.tag_name)) IN ('html5/css3', 'html（h5）', 'div+css', 'html/css3标准');

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-ACTIVEMQ'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'activemq';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-KAFKA'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'kafka';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-SPRING-BOOT'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'springboot';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-PYTHON'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'python';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-CPP'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED'
  AND LOWER(TRIM(jt.tag_name)) IN ('c++开发经验', 'c/c++开发经验', 'c++', 'c/c++');

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-JQUERY'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'jquery';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-BOOTSTRAP'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'bootstrap';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-CASSANDRA'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'cassandra';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-HIVE'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'hive';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-SPRING'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'spring';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-SPRING-MVC'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'springmvc';

UPDATE `tag_mapping` tm
JOIN `job_tag` jt ON jt.id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = 'STD-SPRING-CLOUD'
SET tm.std_tag_id = st.id, tm.map_status = 'MAPPED', tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED' AND LOWER(TRIM(jt.tag_name)) = 'springcloud';

-- 课程侧断链修复：按名称重新绑定 source_tag_ref 到 data_db 现有标准标签 id（LR-03）。
UPDATE `curriculum_db`.`tag_sync` ts
JOIN `data_db`.`std_skill_tag` st ON st.tag_name = 'Java' AND st.tag_type = '技能' AND st.status = 'ACTIVE'
SET ts.source_tag_ref = CAST(st.id AS CHAR)
WHERE ts.tag_kind = 'STD' AND ts.tag_name = 'Java';

UPDATE `curriculum_db`.`tag_sync` ts
JOIN `data_db`.`std_skill_tag` st ON st.tag_code = 'STD-SPRING'
SET ts.source_tag_ref = CAST(st.id AS CHAR)
WHERE ts.tag_kind = 'STD' AND ts.tag_name = 'Spring';
