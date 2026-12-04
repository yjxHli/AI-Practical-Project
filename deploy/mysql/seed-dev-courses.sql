-- 开发环境示例数据：计算机相关课程与知识技能点
-- 参考 prototype.html 课程体系页的课程目录生成，用于本地联调与演示。
-- 幂等：重复执行不会产生重复课程体系、课程或技能点。
USE `curriculum_db`;

INSERT INTO `course_system` (`major_name`, `academic_year`, `version_no`, `remark`)
SELECT '软件工程', '2026-2027', 'V3.2', '示例课程体系（参考前端原型课程目录）'
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM `course_system`
  WHERE `major_name` = '软件工程'
    AND `academic_year` = '2026-2027'
    AND `version_no` = 'V3.2'
);

SET @system_id = (
  SELECT `id` FROM `course_system`
  WHERE `major_name` = '软件工程'
    AND `academic_year` = '2026-2027'
    AND `version_no` = 'V3.2'
  LIMIT 1
);

-- 专业核心课
INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '软件工程', 'SE-201', 'CORE', '第 5 学期', 4.0, 64,
  '陈明 · 软件工程课程组',
  '面向软件工程、智能应用开发等岗位群，培养需求分析、系统设计、开发实现、测试验证与部署运维的工程化能力，强化 AI 协同开发规范与软件工程伦理意识。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '需求工程与 AI 辅助需求分析', 'content', '用例建模、用户故事与 AI 辅助需求澄清实验', 'hours', 10),
    JSON_OBJECT('unitName', '软件体系结构与系统设计', 'content', '分层架构、微服务与设计模式权衡', 'hours', 12),
    JSON_OBJECT('unitName', 'AI 协同开发与代码评审', 'content', '智能编码工具、代码评审与责任边界', 'hours', 14),
    JSON_OBJECT('unitName', '测试验证与部署运维', 'content', '自动化测试、持续集成与容器化部署', 'hours', 16),
    JSON_OBJECT('unitName', '工程伦理与项目复盘', 'content', '开源许可、数据安全与项目复盘', 'hours', 12)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'SE-201');

INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '数据结构与算法', 'SE-202', 'CORE', '第 3 学期', 4.0, 64,
  '李静 · 算法课程组',
  '掌握线性表、树、图等核心数据结构与常用算法设计策略，能针对实际问题选择合适的数据组织方式并分析时间与空间复杂度。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '线性结构与栈队列', 'content', '数组、链表、栈、队列及典型应用', 'hours', 16),
    JSON_OBJECT('unitName', '树与堆', 'content', '二叉树、平衡树、堆与优先队列', 'hours', 16),
    JSON_OBJECT('unitName', '图与最短路径', 'content', '图的遍历、最小生成树与最短路径', 'hours', 16),
    JSON_OBJECT('unitName', '排序与算法设计', 'content', '排序、查找、动态规划与贪心策略', 'hours', 16)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'SE-202');

INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '数据库原理', 'SE-203', 'CORE', '第 4 学期', 3.5, 56,
  '王磊 · 数据库课程组',
  '理解关系模型与事务机制，能完成数据库设计、SQL 开发、索引优化与基础运维，具备数据一致性与安全合规意识。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '关系模型与 SQL', 'content', '关系代数、SQL 查询与约束', 'hours', 16),
    JSON_OBJECT('unitName', '数据库设计与范式', 'content', 'E-R 建模、范式与表结构设计', 'hours', 14),
    JSON_OBJECT('unitName', '事务与并发控制', 'content', '事务隔离级别、锁与并发问题', 'hours', 14),
    JSON_OBJECT('unitName', '索引与性能优化', 'content', '索引结构、执行计划与查询优化', 'hours', 12)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'SE-203');

INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '计算机网络', 'SE-204', 'CORE', '第 4 学期', 3.0, 48,
  '赵敏 · 网络课程组',
  '掌握 TCP/IP 协议栈与常见网络服务原理，能完成基础网络配置、抓包分析与故障排查。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '网络体系结构', 'content', 'OSI 与 TCP/IP 分层模型', 'hours', 10),
    JSON_OBJECT('unitName', '传输层与应用层', 'content', 'TCP/UDP、HTTP 与 DNS', 'hours', 14),
    JSON_OBJECT('unitName', '网络编程', 'content', 'Socket 编程与接口调试', 'hours', 12),
    JSON_OBJECT('unitName', '网络安全基础', 'content', '加密、认证与常见攻击防护', 'hours', 12)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'SE-204');

INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '操作系统', 'SE-205', 'CORE', '第 4 学期', 3.5, 56,
  '周涛 · 系统课程组',
  '理解进程、内存、文件与设备管理机制，能分析常见系统性能问题并完成基础 Linux 运维。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '进程与线程', 'content', '调度、同步与死锁', 'hours', 16),
    JSON_OBJECT('unitName', '内存管理', 'content', '分页、虚拟内存与置换算法', 'hours', 14),
    JSON_OBJECT('unitName', '文件与 I/O', 'content', '文件系统、缓冲与设备管理', 'hours', 14),
    JSON_OBJECT('unitName', 'Linux 系统实践', 'content', '常用命令、权限与性能观测', 'hours', 12)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'SE-205');

INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '面向对象程序设计', 'SE-206', 'CORE', '第 2 学期', 4.0, 64,
  '孙悦 · 程序设计课程组',
  '掌握面向对象编程思想与常用设计模式，能使用 Java 完成模块化程序设计、单元测试与版本管理。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '语言基础与工具链', 'content', '语法、类型系统、Git 与构建工具', 'hours', 14),
    JSON_OBJECT('unitName', '面向对象建模', 'content', '封装、继承、多态与接口', 'hours', 16),
    JSON_OBJECT('unitName', '集合与异常处理', 'content', '常用集合、泛型与异常机制', 'hours', 16),
    JSON_OBJECT('unitName', '单元测试与重构', 'content', 'JUnit、测试驱动开发与重构', 'hours', 18)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'SE-206');

-- 专业方向课
INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '人工智能导论', 'AI-301', 'DIRECTION', '第 5 学期', 3.0, 48,
  '吴楠 · 人工智能课程组',
  '建立人工智能核心概念与工程应用认知，理解机器学习、大模型与智能体开发的基本流程与评价方法。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '人工智能概述', 'content', '发展脉络、典型任务与伦理边界', 'hours', 8),
    JSON_OBJECT('unitName', '机器学习基础', 'content', '监督学习、特征工程与模型评估', 'hours', 14),
    JSON_OBJECT('unitName', '大模型与提示词工程', 'content', '模型调用、提示词设计与输出评估', 'hours', 14),
    JSON_OBJECT('unitName', '智能体应用认知', 'content', '工具调用、工作流与智能体评测', 'hours', 12)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'AI-301');

INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '云原生开发', 'SE-311', 'DIRECTION', '第 6 学期', 3.0, 48,
  '郑凯 · 软件工程课程组',
  '掌握容器化、微服务与服务治理技术，能完成云原生应用的构建、部署与可观测性建设。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '容器与镜像', 'content', 'Docker 基础、镜像构建与编排', 'hours', 12),
    JSON_OBJECT('unitName', '微服务架构', 'content', '服务拆分、网关与配置中心', 'hours', 14),
    JSON_OBJECT('unitName', '服务治理', 'content', '注册发现、限流熔断与链路追踪', 'hours', 12),
    JSON_OBJECT('unitName', '可观测性实践', 'content', '日志、指标、追踪与告警', 'hours', 10)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'SE-311');

INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '数据治理', 'DATA-302', 'DIRECTION', '第 6 学期', 2.5, 40,
  '冯雪 · 数据科学课程组',
  '理解数据标准、数据质量与数据安全治理体系，能设计指标口径与数据质量规则并落地数据资产目录。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '数据治理体系', 'content', '治理框架、组织与流程', 'hours', 8),
    JSON_OBJECT('unitName', '数据标准与资产', 'content', '主数据、元数据与资产目录', 'hours', 10),
    JSON_OBJECT('unitName', '数据质量', 'content', '质量维度、规则与监控', 'hours', 12),
    JSON_OBJECT('unitName', '数据安全与合规', 'content', '分级分类、脱敏与合规要求', 'hours', 10)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'DATA-302');

INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '智能应用开发', 'AI-312', 'DIRECTION', '第 6 学期', 3.0, 48,
  '吴楠 · 人工智能课程组',
  '掌握大模型应用开发与检索增强生成（RAG）工程方法，能完成企业知识库问答与智能体应用的开发与评测。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '大模型应用架构', 'content', '模型接入、会话管理与成本控制', 'hours', 12),
    JSON_OBJECT('unitName', 'RAG 与向量检索', 'content', '知识库构建、切分、向量化与召回', 'hours', 14),
    JSON_OBJECT('unitName', '智能体开发', 'content', '工具调用、工作流编排与多智能体协作', 'hours', 12),
    JSON_OBJECT('unitName', '应用评测与上线', 'content', '效果评测、安全护栏与灰度发布', 'hours', 10)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'AI-312');

-- 实践课程
INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '软件工程综合实践', 'SE-P01', 'PRACTICE', '第 6 学期', 4.0, 64,
  '陈明 · 软件工程课程组',
  '以团队项目贯穿需求、设计、开发、测试与部署全流程，产出一套可运行、可评审的软件系统与工程文档。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '项目立项与需求分析', 'content', '选题、需求调研与范围界定', 'hours', 16),
    JSON_OBJECT('unitName', '迭代开发与代码评审', 'content', '敏捷迭代、代码评审与持续集成', 'hours', 24),
    JSON_OBJECT('unitName', '测试与部署', 'content', '自动化测试、部署与上线演练', 'hours', 14),
    JSON_OBJECT('unitName', '项目答辩与复盘', 'content', '成果演示、文档评审与复盘', 'hours', 10)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'SE-P01');

INSERT INTO `course` (`course_system_id`, `course_name`, `course_code`, `catalog`,
  `semester`, `credits`, `hours`, `owner`, `positioning_goal`, `syllabus_json`)
SELECT @system_id, '企业级项目实训', 'SE-P02', 'PRACTICE', '第 7 学期', 6.0, 96,
  '郑凯 · 软件工程课程组',
  '在企业真实业务场景中完成岗位化实训，覆盖工程规范、协作流程、质量门禁与交付验收。',
  JSON_ARRAY(
    JSON_OBJECT('unitName', '企业规范与环境搭建', 'content', '开发规范、权限与协作工具', 'hours', 16),
    JSON_OBJECT('unitName', '业务模块开发', 'content', '按岗位分工完成业务模块', 'hours', 40),
    JSON_OBJECT('unitName', '质量门禁与联调', 'content', '代码扫描、测试与联调', 'hours', 24),
    JSON_OBJECT('unitName', '交付验收与总结', 'content', '交付评审、运维交接与总结', 'hours', 16)
  )
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `course` WHERE `course_system_id` = @system_id AND `course_code` = 'SE-P02');

-- 知识技能点（以《软件工程》为例，参考原型课程详情）
INSERT INTO `skill_point` (`course_id`, `skill_point_code`, `module_name`, `point_name`,
  `ability_goal`, `bloom_level`)
SELECT c.`id`, 'KP-SE-01', '需求工程', '软件需求分析与建模',
  '能运用用例、用户故事与领域模型表达并验证需求', 'APPLY'
FROM `course` c
WHERE c.`course_system_id` = @system_id AND c.`course_code` = 'SE-201'
  AND NOT EXISTS (
    SELECT 1 FROM `skill_point` sp WHERE sp.`course_id` = c.`id` AND sp.`skill_point_code` = 'KP-SE-01');

INSERT INTO `skill_point` (`course_id`, `skill_point_code`, `module_name`, `point_name`,
  `ability_goal`, `bloom_level`)
SELECT c.`id`, 'KP-SE-02', '系统设计', '软件体系结构与设计模式',
  '能针对业务场景选择分层、微服务等架构并说明权衡', 'ANALYZE'
FROM `course` c
WHERE c.`course_system_id` = @system_id AND c.`course_code` = 'SE-201'
  AND NOT EXISTS (
    SELECT 1 FROM `skill_point` sp WHERE sp.`course_id` = c.`id` AND sp.`skill_point_code` = 'KP-SE-02');

INSERT INTO `skill_point` (`course_id`, `skill_point_code`, `module_name`, `point_name`,
  `ability_goal`, `bloom_level`)
SELECT c.`id`, 'KP-SE-03', 'AI 协同开发', '智能编码与代码评审',
  '能使用 AI 编程工具生成、审查代码并说明责任边界', 'APPLY'
FROM `course` c
WHERE c.`course_system_id` = @system_id AND c.`course_code` = 'SE-201'
  AND NOT EXISTS (
    SELECT 1 FROM `skill_point` sp WHERE sp.`course_id` = c.`id` AND sp.`skill_point_code` = 'KP-SE-03');

INSERT INTO `skill_point` (`course_id`, `skill_point_code`, `module_name`, `point_name`,
  `ability_goal`, `bloom_level`)
SELECT c.`id`, 'KP-SE-04', '测试验证', '自动化测试与质量门禁',
  '能为持续集成流程设计自动化测试与质量门禁规则', 'CREATE'
FROM `course` c
WHERE c.`course_system_id` = @system_id AND c.`course_code` = 'SE-201'
  AND NOT EXISTS (
    SELECT 1 FROM `skill_point` sp WHERE sp.`course_id` = c.`id` AND sp.`skill_point_code` = 'KP-SE-04');

INSERT INTO `skill_point` (`course_id`, `skill_point_code`, `module_name`, `point_name`,
  `ability_goal`, `bloom_level`)
SELECT c.`id`, 'KP-SE-05', '部署运维', '云原生部署与可观测性',
  '能完成容器化部署、日志追踪与基础性能监控', 'APPLY'
FROM `course` c
WHERE c.`course_system_id` = @system_id AND c.`course_code` = 'SE-201'
  AND NOT EXISTS (
    SELECT 1 FROM `skill_point` sp WHERE sp.`course_id` = c.`id` AND sp.`skill_point_code` = 'KP-SE-05');

INSERT INTO `skill_point` (`course_id`, `skill_point_code`, `module_name`, `point_name`,
  `ability_goal`, `bloom_level`)
SELECT c.`id`, 'KP-SE-06', '工程素养', '软件项目协作与工程伦理',
  '能在团队协作中遵守版本管理、开源许可与数据安全规范', 'UNDERSTAND'
FROM `course` c
WHERE c.`course_system_id` = @system_id AND c.`course_code` = 'SE-201'
  AND NOT EXISTS (
    SELECT 1 FROM `skill_point` sp WHERE sp.`course_id` = c.`id` AND sp.`skill_point_code` = 'KP-SE-06');

INSERT INTO `skill_point` (`course_id`, `skill_point_code`, `module_name`, `point_name`,
  `ability_goal`, `bloom_level`)
SELECT c.`id`, 'KP-AI-05', '智能应用模块', '检索增强生成系统设计',
  '能设计企业知识库的检索、生成与评测链路', 'CREATE'
FROM `course` c
WHERE c.`course_system_id` = @system_id AND c.`course_code` = 'SE-201'
  AND NOT EXISTS (
    SELECT 1 FROM `skill_point` sp WHERE sp.`course_id` = c.`id` AND sp.`skill_point_code` = 'KP-AI-05');

-- 技能点与产业技能标签关联（仅关联本地已同步的标签，缺失时跳过）
SET @tag_java = (SELECT MIN(`id`) FROM `tag_sync` WHERE `tag_name` = 'Java');
SET @tag_git = (SELECT MIN(`id`) FROM `tag_sync` WHERE `tag_name` = 'Git');
SET @tag_unit_test = (SELECT MIN(`id`) FROM `tag_sync` WHERE `tag_name` = '单元测试');

INSERT INTO `skill_point_tag_link` (`skill_point_id`, `tag_sync_id`)
SELECT sp.`id`, @tag_java
FROM `skill_point` sp
WHERE sp.`skill_point_code` = 'KP-SE-03' AND @tag_java IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `skill_point_tag_link` l
    WHERE l.`skill_point_id` = sp.`id` AND l.`tag_sync_id` = @tag_java);

INSERT INTO `skill_point_tag_link` (`skill_point_id`, `tag_sync_id`)
SELECT sp.`id`, @tag_unit_test
FROM `skill_point` sp
WHERE sp.`skill_point_code` = 'KP-SE-04' AND @tag_unit_test IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `skill_point_tag_link` l
    WHERE l.`skill_point_id` = sp.`id` AND l.`tag_sync_id` = @tag_unit_test);

INSERT INTO `skill_point_tag_link` (`skill_point_id`, `tag_sync_id`)
SELECT sp.`id`, @tag_git
FROM `skill_point` sp
WHERE sp.`skill_point_code` = 'KP-SE-06' AND @tag_git IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `skill_point_tag_link` l
    WHERE l.`skill_point_id` = sp.`id` AND l.`tag_sync_id` = @tag_git);
