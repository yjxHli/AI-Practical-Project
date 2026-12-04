-- 技能标签映射缺口修复（第二阶段，2026-12-03 用户裁决：长尾组合标签拆分 + 课程侧补标签）
-- 1) 继续扩充标准目录：MyBatis/前端/大数据/运维/工程能力类
-- 2) 长尾组合标签按“包含关系”归一到主标准标签（一条 job_tag 映射一个主标签）
-- 3) 课程侧新增 STD 标签并补齐空技能点关联，Git/单元测试由 INDUSTRY 切换为 STD
-- 可重复执行：标准标签按 tag_code 幂等；映射仅处理 UNMAPPED；课程链接按 NOT EXISTS 幂等。

USE `data_db`;

INSERT INTO `std_skill_tag` (`tag_code`, `tag_name`, `tag_type`, `category`, `status`)
VALUES
  ('STD-MYBATIS',       'MyBatis',         '工具',     '框架',     'ACTIVE'),
  ('STD-VUE',           'Vue.js',          '工具',     '前端',     'ACTIVE'),
  ('STD-DOCKER',        'Docker',          '工具',     '运维',     'ACTIVE'),
  ('STD-KUBERNETES',    'Kubernetes',      '工具',     '运维',     'ACTIVE'),
  ('STD-RABBITMQ',      'RabbitMQ',        '工具',     '中间件',   'ACTIVE'),
  ('STD-ELASTICSEARCH', 'Elasticsearch',   '工具',     '大数据',   'ACTIVE'),
  ('STD-FLINK',         'Flink',           '工具',     '大数据',   'ACTIVE'),
  ('STD-SPARK',         'Spark',           '工具',     '大数据',   'ACTIVE'),
  ('STD-HADOOP',        'Hadoop',          '工具',     '大数据',   'ACTIVE'),
  ('STD-TOMCAT',        'Tomcat',          '工具',     '中间件',   'ACTIVE'),
  ('STD-NGINX',         'Nginx',           '工具',     '运维',     'ACTIVE'),
  ('STD-GIT',           'Git',             '工具',     '研发工具', 'ACTIVE'),
  ('STD-UNIT-TEST',     '单元测试',        '工程能力', '测试',     'ACTIVE'),
  ('STD-REQUIREMENT',   '需求分析',        '技能',     '工程能力', 'ACTIVE'),
  ('STD-DESIGN-PATTERN','设计模式',        '工程能力', '架构设计', 'ACTIVE'),
  ('STD-CLOUD-NATIVE',  '云原生',          '工程能力', '运维',     'ACTIVE'),
  ('STD-LLM-APP',       '大模型应用开发',  '技能',     '人工智能', 'ACTIVE'),
  ('STD-ML',            '机器学习',        '技能',     '人工智能', 'ACTIVE')
ON DUPLICATE KEY UPDATE
  `tag_name` = VALUES(`tag_name`),
  `tag_type` = VALUES(`tag_type`),
  `category` = VALUES(`category`);

-- 长尾组合标签归一：按包含关系选主标签，具体框架优先于泛化 Spring。
DROP TEMPORARY TABLE IF EXISTS `tmp_tag_remap`;
CREATE TEMPORARY TABLE `tmp_tag_remap` (
  `job_tag_id` BIGINT UNSIGNED NOT NULL PRIMARY KEY,
  `tag_code` VARCHAR(32) NULL
);

INSERT IGNORE INTO `tmp_tag_remap` (`job_tag_id`, `tag_code`)
SELECT t.job_tag_id, t.tag_code
FROM (
  SELECT jt.id AS job_tag_id,
    CASE
      WHEN LOWER(jt.tag_name) LIKE '%springboot%' OR LOWER(jt.tag_name) LIKE '%spring boot%' THEN 'STD-SPRING-BOOT'
      WHEN LOWER(jt.tag_name) LIKE '%springmvc%' OR LOWER(jt.tag_name) LIKE '%spring mvc%' THEN 'STD-SPRING-MVC'
      WHEN LOWER(jt.tag_name) LIKE '%springcloud%' OR LOWER(jt.tag_name) LIKE '%spring cloud%' THEN 'STD-SPRING-CLOUD'
      WHEN LOWER(jt.tag_name) LIKE '%mybatis%' THEN 'STD-MYBATIS'
      WHEN LOWER(jt.tag_name) LIKE '%mysql%' THEN 'STD-MYSQL'
      WHEN LOWER(jt.tag_name) LIKE '%oracle%' THEN 'STD-ORACLE'
      WHEN LOWER(jt.tag_name) LIKE '%redis%' THEN 'STD-REDIS'
      WHEN LOWER(jt.tag_name) LIKE '%mongodb%' THEN 'STD-MONGODB'
      WHEN LOWER(jt.tag_name) LIKE '%hbase%' THEN 'STD-HBASE'
      WHEN LOWER(jt.tag_name) LIKE '%cassandra%' THEN 'STD-CASSANDRA'
      WHEN LOWER(jt.tag_name) LIKE '%hive%' THEN 'STD-HIVE'
      WHEN LOWER(jt.tag_name) LIKE '%hadoop%' THEN 'STD-HADOOP'
      WHEN LOWER(jt.tag_name) LIKE '%spark%' THEN 'STD-SPARK'
      WHEN LOWER(jt.tag_name) LIKE '%flink%' THEN 'STD-FLINK'
      WHEN LOWER(jt.tag_name) LIKE '%elasticsearch%' OR LOWER(jt.tag_name) LIKE '%elk%' THEN 'STD-ELASTICSEARCH'
      WHEN LOWER(jt.tag_name) LIKE '%docker%' THEN 'STD-DOCKER'
      WHEN LOWER(jt.tag_name) LIKE '%kubernetes%' OR LOWER(jt.tag_name) LIKE '%k8s%' THEN 'STD-KUBERNETES'
      WHEN LOWER(jt.tag_name) LIKE '%nginx%' THEN 'STD-NGINX'
      WHEN LOWER(jt.tag_name) LIKE '%tomcat%' THEN 'STD-TOMCAT'
      WHEN LOWER(jt.tag_name) LIKE '%linux%' OR LOWER(jt.tag_name) LIKE '%unix%' THEN 'STD-LINUX'
      WHEN LOWER(jt.tag_name) LIKE '%git%' THEN 'STD-GIT'
      WHEN LOWER(jt.tag_name) LIKE '%python%' THEN 'STD-PYTHON'
      WHEN jt.tag_name LIKE '%C++%' OR jt.tag_name LIKE '%C/C++%' THEN 'STD-CPP'
      WHEN LOWER(jt.tag_name) LIKE '%vue%' THEN 'STD-VUE'
      WHEN LOWER(jt.tag_name) LIKE '%jquery%' THEN 'STD-JQUERY'
      WHEN LOWER(jt.tag_name) LIKE '%bootstrap%' THEN 'STD-BOOTSTRAP'
      WHEN LOWER(jt.tag_name) LIKE '%html%' OR LOWER(jt.tag_name) LIKE '%div+css%' OR LOWER(jt.tag_name) LIKE '%h5%' THEN 'STD-HTML-CSS'
      WHEN LOWER(jt.tag_name) LIKE '%kafka%' THEN 'STD-KAFKA'
      WHEN LOWER(jt.tag_name) LIKE '%activemq%' THEN 'STD-ACTIVEMQ'
      WHEN LOWER(jt.tag_name) LIKE '%rabbitmq%' THEN 'STD-RABBITMQ'
      WHEN jt.tag_name LIKE '%单元测试%' OR jt.tag_name LIKE '%白盒%' THEN 'STD-UNIT-TEST'
      WHEN jt.tag_name LIKE '%需求分析%' THEN 'STD-REQUIREMENT'
      WHEN jt.tag_name LIKE '%设计模式%' THEN 'STD-DESIGN-PATTERN'
      WHEN jt.tag_name LIKE '%云原生%' OR jt.tag_name LIKE '%容器化%' THEN 'STD-CLOUD-NATIVE'
      WHEN LOWER(jt.tag_name) LIKE '%大模型%' OR LOWER(jt.tag_name) LIKE '%llm%' OR LOWER(jt.tag_name) LIKE '%rag%' THEN 'STD-LLM-APP'
      WHEN jt.tag_name LIKE '%机器学习%' OR jt.tag_name LIKE '%深度学习%' THEN 'STD-ML'
      WHEN LOWER(jt.tag_name) LIKE '%spring%' THEN 'STD-SPRING'
      ELSE NULL
    END AS tag_code
  FROM job_tag jt
  JOIN tag_mapping tm ON tm.job_tag_id = jt.id AND tm.map_status = 'UNMAPPED'
  WHERE jt.tag_name NOT REGEXP '沟通|团队|抗压|责任心|学习能力|英语|出差|学历|营销|销售|财务|法律|公关|人际|活动|制度|工艺|设备|风机|净化器'
    AND jt.tag_name NOT LIKE '%产品结构%'
) t
WHERE t.tag_code IS NOT NULL;

UPDATE `tag_mapping` tm
JOIN `tmp_tag_remap` r ON r.job_tag_id = tm.job_tag_id
JOIN `std_skill_tag` st ON st.tag_code = r.tag_code COLLATE utf8mb4_general_ci
SET tm.std_tag_id = st.id,
    tm.map_status = 'MAPPED',
    tm.map_method = 'APPROX'
WHERE tm.map_status = 'UNMAPPED';

DROP TEMPORARY TABLE IF EXISTS `tmp_tag_remap`;

-- 课程侧：新增 STD 标签同步行（source_tag_ref = data_db.std_skill_tag.id）。
INSERT INTO `curriculum_db`.`tag_sync`
  (`tag_kind`, `source_tag_ref`, `tag_code`, `tag_name`, `tag_type`, `synced_at`)
SELECT 'STD', CAST(st.id AS CHAR), st.tag_code, st.tag_name, st.tag_type, NOW()
FROM `data_db`.`std_skill_tag` st
WHERE st.tag_code IN
      ('STD-GIT', 'STD-UNIT-TEST', 'STD-REQUIREMENT', 'STD-DESIGN-PATTERN',
       'STD-CLOUD-NATIVE', 'STD-LLM-APP')
  AND NOT EXISTS (
      SELECT 1 FROM `curriculum_db`.`tag_sync` ts
      WHERE ts.tag_kind = 'STD'
        AND ts.tag_name = st.tag_name COLLATE utf8mb4_general_ci
  );

-- 已有 INDUSTRY Git/单元测试链接切换为 STD，避免同一技能点重复展示。
UPDATE `curriculum_db`.`skill_point_tag_link` l
JOIN `curriculum_db`.`tag_sync` industry
  ON industry.id = l.tag_sync_id AND industry.tag_kind = 'INDUSTRY'
JOIN `curriculum_db`.`tag_sync` std
  ON std.tag_kind = 'STD' AND std.tag_name = industry.tag_name
SET l.tag_sync_id = std.id
WHERE industry.tag_name IN ('Git', '单元测试');

-- 补齐无关联标签的技能点：需求分析 / 设计模式 / 云原生 / 大模型应用开发。
INSERT INTO `curriculum_db`.`skill_point_tag_link` (`skill_point_id`, `tag_sync_id`)
SELECT sp.id, ts.id
FROM `curriculum_db`.`skill_point` sp
JOIN `curriculum_db`.`tag_sync` ts ON ts.tag_kind = 'STD'
 AND (
      (sp.point_name LIKE '%需求分析%' AND ts.tag_name = '需求分析')
   OR (sp.point_name LIKE '%体系结构%' AND ts.tag_name = '设计模式')
   OR (sp.point_name LIKE '%云原生%' AND ts.tag_name = '云原生')
   OR (sp.point_name LIKE '%检索增强%' AND ts.tag_name = '大模型应用开发')
 )
WHERE NOT EXISTS (
    SELECT 1 FROM `curriculum_db`.`skill_point_tag_link` l
    WHERE l.skill_point_id = sp.id AND l.tag_sync_id = ts.id
);
