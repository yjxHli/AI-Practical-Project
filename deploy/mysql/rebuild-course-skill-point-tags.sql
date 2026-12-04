-- 12 门课程知识技能点与关联技能标签重建（幂等，可重复执行）
-- 规则：每门课程 7 个知识技能点，每个技能点 2 个关联技能标签；
-- 同一课程内标签不重复，跨课程标签也不重复。
-- 依据：spec.md#REQ-18、REQ-53；plan.md#3.2 /course-updates/tag-sync。

USE `curriculum_db`;

SET @system_id = (
  SELECT `id` FROM `course_system`
  WHERE `major_name` = '软件工程'
    AND `academic_year` = '2026-2027'
    AND `version_no` = 'V3.2'
  LIMIT 1
);

CREATE TEMPORARY TABLE `tmp_std_tags` (
  `tag_code` VARCHAR(32) NOT NULL,
  `tag_name` VARCHAR(128) NOT NULL,
  `tag_type` VARCHAR(16) NOT NULL,
  `category` VARCHAR(64) NOT NULL
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `tmp_std_tags` (`tag_code`, `tag_name`, `tag_type`, `category`) VALUES
  ('STD-REQUIREMENT', '需求分析', '技能', '工程能力'),
  ('STD-KP-001', 'UML', '技能', '软件工程'),
  ('STD-MICROSERVICE', '微服务', '技能', '架构设计'),
  ('STD-DESIGN-PATTERN', '设计模式', '工程能力', '架构设计'),
  ('STD-LLM-APP', '大模型应用开发', '技能', '人工智能'),
  ('STD-CODE-REVIEW', '代码评审', '工程能力', '工程素养'),
  ('STD-AUTO-TEST', '自动化测试', '工程能力', '测试'),
  ('STD-CICD', 'CI/CD', '工具', 'DevOps'),
  ('STD-KUBERNETES', 'Kubernetes', '工具', '运维'),
  ('STD-KP-002', '可观测性', '技能', '软件工程'),
  ('STD-TEAM-COLLAB', '团队协作', '工程能力', '工程素养'),
  ('STD-SAFETY-COMPLIANCE', '安全合规', '工程能力', '安全合规'),
  ('STD-RAG', 'RAG', '技能', '人工智能'),
  ('STD-VECTOR-DB', '向量数据库', '工具', '人工智能'),
  ('STD-DATA-STRUCTURE', '数据结构与算法', '技能', '算法'),
  ('STD-KP-003', '算法设计', '技能', '数据结构'),
  ('STD-KP-004', '数组', '技能', '数据结构'),
  ('STD-KP-005', '链表', '技能', '数据结构'),
  ('STD-KP-006', '栈', '技能', '数据结构'),
  ('STD-KP-007', '队列', '技能', '数据结构'),
  ('STD-KP-008', '二叉树', '技能', '数据结构'),
  ('STD-KP-009', '哈夫曼树', '技能', '数据结构'),
  ('STD-KP-010', '图算法', '技能', '数据结构'),
  ('STD-KP-011', '最短路径', '技能', '数据结构'),
  ('STD-KP-012', '查找算法', '技能', '数据结构'),
  ('STD-KP-013', '哈希表', '技能', '数据结构'),
  ('STD-KP-014', '排序算法', '技能', '数据结构'),
  ('STD-KP-015', '复杂度分析', '技能', '数据结构'),
  ('STD-KP-016', '关系模型', '技能', '数据库'),
  ('STD-SQL', 'SQL', '技能', '数据库'),
  ('STD-KP-017', '数据库系统', '技能', '数据库'),
  ('STD-DB-DESIGN', '数据库设计', '技能', '数据库'),
  ('STD-KP-018', '数据定义', '技能', '数据库'),
  ('STD-KP-019', '数据查询', '技能', '数据库'),
  ('STD-KP-020', '数据库安全', '技能', '数据库'),
  ('STD-KP-021', '完整性约束', '技能', '数据库'),
  ('STD-KP-022', '函数依赖', '技能', '数据库'),
  ('STD-KP-023', '范式理论', '技能', '数据库'),
  ('STD-KP-024', '事务管理', '技能', '数据库'),
  ('STD-KP-025', '并发控制', '技能', '数据库'),
  ('STD-KP-026', '索引结构', '技能', '数据库'),
  ('STD-KP-027', '查询优化', '技能', '数据库'),
  ('STD-TCP-IP', 'TCP/IP', '技能', '网络'),
  ('STD-KP-028', 'Socket编程', '技能', '计算机网络'),
  ('STD-KP-029', 'OSI模型', '技能', '计算机网络'),
  ('STD-KP-030', '网络体系结构', '技能', '计算机网络'),
  ('STD-KP-031', '数据链路层', '技能', '计算机网络'),
  ('STD-KP-032', '以太网', '技能', '计算机网络'),
  ('STD-KP-033', 'IP地址', '技能', '计算机网络'),
  ('STD-KP-034', '子网划分', '技能', '计算机网络'),
  ('STD-KP-035', '路由协议', '技能', '计算机网络'),
  ('STD-KP-036', '路由器', '技能', '计算机网络'),
  ('STD-KP-037', 'TCP协议', '技能', '计算机网络'),
  ('STD-KP-038', 'UDP协议', '技能', '计算机网络'),
  ('STD-KP-039', '网络安全', '技能', '计算机网络'),
  ('STD-KP-040', 'VPN/NAT', '技能', '计算机网络'),
  ('STD-KP-041', '进程管理', '技能', '操作系统'),
  ('STD-KP-042', '内存管理', '技能', '操作系统'),
  ('STD-OS', '操作系统', '技能', '操作系统'),
  ('STD-KP-043', '内核结构', '技能', '操作系统'),
  ('STD-KP-044', '线程调度', '技能', '操作系统'),
  ('STD-KP-045', '调度算法', '技能', '操作系统'),
  ('STD-KP-046', '进程同步', '技能', '操作系统'),
  ('STD-KP-047', '死锁', '技能', '操作系统'),
  ('STD-KP-048', '虚拟内存', '技能', '操作系统'),
  ('STD-KP-049', '分页', '技能', '操作系统'),
  ('STD-KP-050', '文件系统', '技能', '操作系统'),
  ('STD-KP-051', 'I/O管理', '技能', '操作系统'),
  ('STD-LINUX', 'Linux', '工具', '操作系统'),
  ('STD-KP-052', '性能监控', '技能', '操作系统'),
  ('STD-KP-053', '面向对象', '技能', '面向对象程序设计'),
  ('STD-KP-054', 'UML类图', '技能', '面向对象程序设计'),
  ('STD-JAVA-TOOL', 'Java', '工具', '编程语言'),
  ('STD-KP-055', 'Maven', '技能', '面向对象程序设计'),
  ('STD-KP-056', '类与对象', '技能', '面向对象程序设计'),
  ('STD-KP-057', '封装', '技能', '面向对象程序设计'),
  ('STD-KP-058', '继承', '技能', '面向对象程序设计'),
  ('STD-KP-059', '多态', '技能', '面向对象程序设计'),
  ('STD-KP-060', '异常处理', '技能', '面向对象程序设计'),
  ('STD-KP-061', '集合框架', '技能', '面向对象程序设计'),
  ('STD-KP-062', '泛型', '技能', '面向对象程序设计'),
  ('STD-KP-063', 'I/O流', '技能', '面向对象程序设计'),
  ('STD-UNIT-TEST', '单元测试', '工程能力', '测试'),
  ('STD-KP-064', '代码重构', '技能', '面向对象程序设计'),
  ('STD-KP-065', '特征工程', '技能', '人工智能'),
  ('STD-KP-066', '模型评估', '技能', '人工智能'),
  ('STD-KP-067', '人工智能', '技能', '人工智能'),
  ('STD-KP-068', 'AI伦理', '技能', '人工智能'),
  ('STD-ML', '机器学习', '技能', '人工智能'),
  ('STD-KP-069', '监督学习', '技能', '人工智能'),
  ('STD-KP-070', '大模型', '技能', '人工智能'),
  ('STD-KP-071', '提示词工程', '技能', '人工智能'),
  ('STD-KP-072', '智能体', '技能', '人工智能'),
  ('STD-KP-073', '强化学习', '技能', '人工智能'),
  ('STD-KP-074', '深度学习', '技能', '人工智能'),
  ('STD-KP-075', '神经网络', '技能', '人工智能'),
  ('STD-KP-076', '计算机视觉', '技能', '人工智能'),
  ('STD-KP-077', '自然语言处理', '技能', '人工智能'),
  ('STD-KP-078', 'LLM API', '技能', '智能应用开发'),
  ('STD-KP-079', '会话管理', '技能', '智能应用开发'),
  ('STD-KP-080', '成本控制', '技能', '智能应用开发'),
  ('STD-KP-081', '模型路由', '技能', '智能应用开发'),
  ('STD-KP-082', '知识库构建', '技能', '智能应用开发'),
  ('STD-KP-083', '文本切分', '技能', '智能应用开发'),
  ('STD-KP-084', '工具调用', '技能', '智能应用开发'),
  ('STD-KP-085', '工作流编排', '技能', '智能应用开发'),
  ('STD-KP-086', '效果评测', '技能', '智能应用开发'),
  ('STD-KP-087', '安全护栏', '技能', '智能应用开发'),
  ('STD-KP-088', '多智能体', '技能', '智能应用开发'),
  ('STD-KP-089', '记忆管理', '技能', '智能应用开发'),
  ('STD-KP-090', '灰度发布', '技能', '智能应用开发'),
  ('STD-KP-091', '应用监控', '技能', '智能应用开发'),
  ('STD-DATA-GOVERNANCE', '数据治理', '技能', '数据工程'),
  ('STD-KP-092', '数据标准', '技能', '数据治理'),
  ('STD-KP-093', '主数据', '技能', '数据治理'),
  ('STD-KP-094', '元数据', '技能', '数据治理'),
  ('STD-KP-095', '数据质量', '技能', '数据治理'),
  ('STD-KP-096', '数据清洗', '技能', '数据治理'),
  ('STD-KP-097', '数据安全', '技能', '数据治理'),
  ('STD-KP-098', '数据合规', '技能', '数据治理'),
  ('STD-KP-099', '数据资产目录', '技能', '数据治理'),
  ('STD-KP-100', '数据血缘', '技能', '数据治理'),
  ('STD-KP-101', '指标口径', '技能', '数据治理'),
  ('STD-KP-102', '数据建模', '技能', '数据治理'),
  ('STD-KP-103', '数据仓库', '技能', '数据治理'),
  ('STD-KP-104', '数据服务', '技能', '数据治理'),
  ('STD-DOCKER', 'Docker', '工具', '运维'),
  ('STD-KP-105', '容器镜像', '技能', '云原生'),
  ('STD-KP-106', '服务拆分', '技能', '云原生'),
  ('STD-KP-107', 'API网关', '技能', '云原生'),
  ('STD-KP-108', '服务注册发现', '技能', '云原生'),
  ('STD-KP-109', '限流熔断', '技能', '云原生'),
  ('STD-KP-110', '链路追踪', '技能', '云原生'),
  ('STD-KP-111', '日志采集', '技能', '云原生'),
  ('STD-KP-112', '容器编排', '技能', '云原生'),
  ('STD-KP-113', 'Helm', '技能', '云原生'),
  ('STD-KP-114', '配置中心', '技能', '云原生'),
  ('STD-KP-115', '声明式部署', '技能', '云原生'),
  ('STD-KP-116', '弹性伸缩', '技能', '云原生'),
  ('STD-KP-117', '高可用架构', '技能', '云原生'),
  ('STD-KP-118', '项目立项', '技能', '软件工程实践'),
  ('STD-KP-119', '需求调研', '技能', '软件工程实践'),
  ('STD-KP-120', '敏捷开发', '技能', '软件工程实践'),
  ('STD-KP-121', '迭代计划', '技能', '软件工程实践'),
  ('STD-KP-122', '持续集成', '技能', '软件工程实践'),
  ('STD-KP-123', '部署上线', '技能', '软件工程实践'),
  ('STD-KP-124', '项目答辩', '技能', '软件工程实践'),
  ('STD-KP-125', '文档评审', '技能', '软件工程实践'),
  ('STD-KP-126', '团队沟通', '技能', '软件工程实践'),
  ('STD-KP-127', '任务分配', '技能', '软件工程实践'),
  ('STD-KP-128', '质量管理', '技能', '软件工程实践'),
  ('STD-KP-129', '风险管理', '技能', '软件工程实践'),
  ('STD-KP-130', '交付验收', '技能', '软件工程实践'),
  ('STD-KP-131', '项目复盘', '技能', '软件工程实践'),
  ('STD-KP-132', '企业规范', '技能', '企业项目实训'),
  ('STD-KP-133', '开发环境搭建', '技能', '企业项目实训'),
  ('STD-KP-134', '业务建模', '技能', '企业项目实训'),
  ('STD-KP-135', '模块开发', '技能', '企业项目实训'),
  ('STD-KP-136', '代码扫描', '技能', '企业项目实训'),
  ('STD-KP-137', '接口联调', '技能', '企业项目实训'),
  ('STD-KP-138', '生产发布', '技能', '企业项目实训'),
  ('STD-KP-139', '运维交接', '技能', '企业项目实训'),
  ('STD-KP-140', '权限管理', '技能', '企业项目实训'),
  ('STD-KP-141', '数据脱敏', '技能', '企业项目实训'),
  ('STD-KP-142', '项目管理', '技能', '企业项目实训'),
  ('STD-KP-143', '跨团队协作', '技能', '企业项目实训'),
  ('STD-KP-144', '故障排查', '技能', '企业项目实训'),
  ('STD-KP-145', '性能调优', '技能', '企业项目实训');

USE `data_db`;

INSERT INTO `std_skill_tag` (`tag_code`, `tag_name`, `tag_type`, `category`, `status`)
SELECT t.`tag_code`, t.`tag_name`, t.`tag_type`, t.`category`, 'ACTIVE'
FROM `curriculum_db`.`tmp_std_tags` t
WHERE NOT EXISTS (
  SELECT 1 FROM `std_skill_tag` s WHERE s.`tag_code` = t.`tag_code`
);

USE `curriculum_db`;

INSERT INTO `tag_sync` (`tag_kind`, `source_tag_ref`, `tag_code`, `tag_name`, `tag_type`, `synced_at`)
SELECT 'STD', CAST(s.`id` AS CHAR) COLLATE utf8mb4_0900_ai_ci, s.`tag_code`,
       s.`tag_name`, s.`tag_type`, NOW()
FROM `data_db`.`std_skill_tag` s
WHERE NOT EXISTS (
  SELECT 1 FROM `tag_sync` t WHERE t.`tag_kind` = 'STD'
    AND t.`source_tag_ref` = CAST(s.`id` AS CHAR) COLLATE utf8mb4_0900_ai_ci
);

-- 方向课与实践课补齐 6 个知识技能点
CREATE TEMPORARY TABLE `tmp_new_points` (
  `course_code` VARCHAR(64) NOT NULL,
  `skill_point_code` VARCHAR(64) NOT NULL,
  `module_name` VARCHAR(128) NOT NULL,
  `point_name` VARCHAR(128) NOT NULL,
  `ability_goal` VARCHAR(500) NOT NULL,
  `bloom_level` VARCHAR(16) NOT NULL
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `tmp_new_points` VALUES
  ('AI-301', 'KP-AI-301-02', '人工智能概述', '人工智能概述与伦理', '能说明人工智能发展脉络、典型任务与伦理边界', 'UNDERSTAND'),
  ('AI-301', 'KP-AI-301-03', '机器学习基础', '机器学习基础与监督学习', '能完成监督学习建模、特征工程与模型评估', 'APPLY'),
  ('AI-301', 'KP-AI-301-04', '大模型技术', '大模型与提示词工程', '能调用大模型并设计提示词完成典型任务', 'APPLY'),
  ('AI-301', 'KP-AI-301-05', '智能体技术', '智能体系统认知', '能说明智能体结构、工具调用与工作流', 'UNDERSTAND'),
  ('AI-301', 'KP-AI-301-06', '深度学习', '深度学习与神经网络', '能说明神经网络、反向传播与典型深度模型', 'ANALYZE'),
  ('AI-301', 'KP-AI-301-07', '典型应用', '计算机视觉与自然语言处理', '能说明计算机视觉与自然语言处理典型任务', 'UNDERSTAND'),
  ('AI-312', 'KP-AI-312-02', '应用架构', '大模型应用架构', '能设计模型接入、会话管理与成本控制方案', 'APPLY'),
  ('AI-312', 'KP-AI-312-03', '检索增强', 'RAG与向量检索', '能完成知识库构建、文本切分与向量召回', 'APPLY'),
  ('AI-312', 'KP-AI-312-04', '智能体', '智能体开发', '能实现工具调用与工作流编排', 'APPLY'),
  ('AI-312', 'KP-AI-312-05', '应用评测', '应用评测与上线', '能设计效果评测、安全护栏与上线方案', 'CREATE'),
  ('AI-312', 'KP-AI-312-06', '智能体协作', '多智能体协作', '能设计多智能体任务分解与记忆管理', 'CREATE'),
  ('AI-312', 'KP-AI-312-07', '部署发布', '应用部署与灰度', '能完成应用监控与灰度发布', 'APPLY'),
  ('DATA-302', 'KP-DATA-302-02', '数据资产', '数据标准与资产', '能维护主数据、元数据与数据资产目录', 'APPLY'),
  ('DATA-302', 'KP-DATA-302-03', '数据质量', '数据质量', '能设计数据质量维度、规则与监控', 'APPLY'),
  ('DATA-302', 'KP-DATA-302-04', '数据安全', '数据安全与合规', '能设计分级分类、脱敏与合规方案', 'APPLY'),
  ('DATA-302', 'KP-DATA-302-05', '资产目录', '数据资产目录', '能建立数据资产目录与数据血缘', 'CREATE'),
  ('DATA-302', 'KP-DATA-302-06', '指标建模', '指标口径与数据建模', '能统一指标口径并完成数据建模', 'APPLY'),
  ('DATA-302', 'KP-DATA-302-07', '数据服务', '数据仓库与数据服务', '能设计数据仓库分层与数据服务接口', 'CREATE'),
  ('SE-311', 'KP-SE-311-02', '微服务架构', '微服务架构', '能完成服务拆分与API网关设计', 'APPLY'),
  ('SE-311', 'KP-SE-311-03', '服务治理', '服务治理', '能配置服务注册发现、限流熔断', 'APPLY'),
  ('SE-311', 'KP-SE-311-04', '可观测性', '可观测性实践', '能建设链路追踪、日志采集与告警', 'APPLY'),
  ('SE-311', 'KP-SE-311-05', '容器编排', '容器编排', '能使用容器编排与Helm管理应用', 'APPLY'),
  ('SE-311', 'KP-SE-311-06', '配置发布', '配置与发布', '能使用配置中心与声明式部署发布应用', 'APPLY'),
  ('SE-311', 'KP-SE-311-07', '高可用', '弹性与高可用', '能设计弹性伸缩与高可用架构', 'CREATE'),
  ('SE-P01', 'KP-SE-P01-02', '项目迭代', '迭代开发与代码评审', '能制定迭代计划并开展代码评审', 'APPLY'),
  ('SE-P01', 'KP-SE-P01-03', '测试部署', '测试与部署', '能搭建持续集成并完成部署上线', 'APPLY'),
  ('SE-P01', 'KP-SE-P01-04', '答辩复盘', '项目答辩与复盘', '能完成成果演示、文档评审与项目复盘', 'EVALUATE'),
  ('SE-P01', 'KP-SE-P01-05', '团队沟通', '团队协作与沟通', '能进行任务分配与团队沟通', 'APPLY'),
  ('SE-P01', 'KP-SE-P01-06', '质量风险', '质量与风险管理', '能制定质量计划并识别项目风险', 'ANALYZE'),
  ('SE-P01', 'KP-SE-P01-07', '交付总结', '交付验收与总结', '能完成交付验收与项目总结', 'EVALUATE'),
  ('SE-P02', 'KP-SE-P02-02', '业务开发', '业务模块开发', '能完成业务建模与模块开发', 'APPLY'),
  ('SE-P02', 'KP-SE-P02-03', '质量联调', '质量门禁与联调', '能配置代码扫描并完成接口联调', 'APPLY'),
  ('SE-P02', 'KP-SE-P02-04', '交付总结', '交付验收与总结', '能完成生产发布与运维交接', 'APPLY'),
  ('SE-P02', 'KP-SE-P02-05', '权限安全', '权限与安全管理', '能配置权限管理并完成数据脱敏', 'APPLY'),
  ('SE-P02', 'KP-SE-P02-06', '项目协作', '项目管理与协作', '能进行项目管理与跨团队协作', 'APPLY'),
  ('SE-P02', 'KP-SE-P02-07', '故障调优', '故障排查与性能调优', '能定位生产故障并完成性能调优', 'ANALYZE');

INSERT INTO `skill_point` (`course_id`, `skill_point_code`, `module_name`, `point_name`,
  `ability_goal`, `bloom_level`)
SELECT c.`id`, p.`skill_point_code`, p.`module_name`, p.`point_name`,
       p.`ability_goal`, p.`bloom_level`
FROM `tmp_new_points` p
JOIN `course` c ON c.`course_code` = p.`course_code` AND c.`course_system_id` = @system_id
WHERE NOT EXISTS (
  SELECT 1 FROM `skill_point` sp
  WHERE sp.`course_id` = c.`id` AND sp.`skill_point_code` = p.`skill_point_code`
);

DROP TEMPORARY TABLE `tmp_new_points`;

-- 清除 12 门课程旧的标签关联，按新映射重建，确保无重复
DELETE l FROM `skill_point_tag_link` l
JOIN `skill_point` sp ON sp.`id` = l.`skill_point_id`
JOIN `course` c ON c.`id` = sp.`course_id`
WHERE c.`course_system_id` = @system_id
  AND c.`course_code` IN (
    'SE-201','SE-202','SE-203','SE-204','SE-205','SE-206',
    'AI-301','AI-312','DATA-302','SE-311','SE-P01','SE-P02'
  );

CREATE TEMPORARY TABLE `tmp_links` (
  `course_code` VARCHAR(64) NOT NULL,
  `skill_point_code` VARCHAR(64) NOT NULL,
  `tag_code` VARCHAR(32) NOT NULL
) DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `tmp_links` VALUES
  ('SE-201', 'KP-SE-01', 'STD-REQUIREMENT'),
  ('SE-201', 'KP-SE-01', 'STD-KP-001'),
  ('SE-201', 'KP-SE-02', 'STD-MICROSERVICE'),
  ('SE-201', 'KP-SE-02', 'STD-DESIGN-PATTERN'),
  ('SE-201', 'KP-SE-03', 'STD-LLM-APP'),
  ('SE-201', 'KP-SE-03', 'STD-CODE-REVIEW'),
  ('SE-201', 'KP-SE-04', 'STD-AUTO-TEST'),
  ('SE-201', 'KP-SE-04', 'STD-CICD'),
  ('SE-201', 'KP-SE-05', 'STD-KUBERNETES'),
  ('SE-201', 'KP-SE-05', 'STD-KP-002'),
  ('SE-201', 'KP-SE-06', 'STD-TEAM-COLLAB'),
  ('SE-201', 'KP-SE-06', 'STD-SAFETY-COMPLIANCE'),
  ('SE-201', 'KP-AI-05', 'STD-RAG'),
  ('SE-201', 'KP-AI-05', 'STD-VECTOR-DB'),
  ('SE-202', 'KP-SE-202-01', 'STD-DATA-STRUCTURE'),
  ('SE-202', 'KP-SE-202-01', 'STD-KP-003'),
  ('SE-202', 'KP-SE-202-02', 'STD-KP-004'),
  ('SE-202', 'KP-SE-202-02', 'STD-KP-005'),
  ('SE-202', 'KP-SE-202-03', 'STD-KP-006'),
  ('SE-202', 'KP-SE-202-03', 'STD-KP-007'),
  ('SE-202', 'KP-SE-202-04', 'STD-KP-008'),
  ('SE-202', 'KP-SE-202-04', 'STD-KP-009'),
  ('SE-202', 'KP-SE-202-05', 'STD-KP-010'),
  ('SE-202', 'KP-SE-202-05', 'STD-KP-011'),
  ('SE-202', 'KP-SE-202-06', 'STD-KP-012'),
  ('SE-202', 'KP-SE-202-06', 'STD-KP-013'),
  ('SE-202', 'KP-SE-202-07', 'STD-KP-014'),
  ('SE-202', 'KP-SE-202-07', 'STD-KP-015'),
  ('SE-203', 'KP-SE-203-01', 'STD-KP-016'),
  ('SE-203', 'KP-SE-203-01', 'STD-SQL'),
  ('SE-203', 'KP-SE-203-02', 'STD-KP-017'),
  ('SE-203', 'KP-SE-203-02', 'STD-DB-DESIGN'),
  ('SE-203', 'KP-SE-203-03', 'STD-KP-018'),
  ('SE-203', 'KP-SE-203-03', 'STD-KP-019'),
  ('SE-203', 'KP-SE-203-04', 'STD-KP-020'),
  ('SE-203', 'KP-SE-203-04', 'STD-KP-021'),
  ('SE-203', 'KP-SE-203-05', 'STD-KP-022'),
  ('SE-203', 'KP-SE-203-05', 'STD-KP-023'),
  ('SE-203', 'KP-SE-203-06', 'STD-KP-024'),
  ('SE-203', 'KP-SE-203-06', 'STD-KP-025'),
  ('SE-203', 'KP-SE-203-07', 'STD-KP-026'),
  ('SE-203', 'KP-SE-203-07', 'STD-KP-027'),
  ('SE-204', 'KP-SE-204-01', 'STD-TCP-IP'),
  ('SE-204', 'KP-SE-204-01', 'STD-KP-028'),
  ('SE-204', 'KP-SE-204-02', 'STD-KP-029'),
  ('SE-204', 'KP-SE-204-02', 'STD-KP-030'),
  ('SE-204', 'KP-SE-204-03', 'STD-KP-031'),
  ('SE-204', 'KP-SE-204-03', 'STD-KP-032'),
  ('SE-204', 'KP-SE-204-04', 'STD-KP-033'),
  ('SE-204', 'KP-SE-204-04', 'STD-KP-034'),
  ('SE-204', 'KP-SE-204-05', 'STD-KP-035'),
  ('SE-204', 'KP-SE-204-05', 'STD-KP-036'),
  ('SE-204', 'KP-SE-204-06', 'STD-KP-037'),
  ('SE-204', 'KP-SE-204-06', 'STD-KP-038'),
  ('SE-204', 'KP-SE-204-07', 'STD-KP-039'),
  ('SE-204', 'KP-SE-204-07', 'STD-KP-040'),
  ('SE-205', 'KP-SE-205-01', 'STD-KP-041'),
  ('SE-205', 'KP-SE-205-01', 'STD-KP-042'),
  ('SE-205', 'KP-SE-205-02', 'STD-OS'),
  ('SE-205', 'KP-SE-205-02', 'STD-KP-043'),
  ('SE-205', 'KP-SE-205-03', 'STD-KP-044'),
  ('SE-205', 'KP-SE-205-03', 'STD-KP-045'),
  ('SE-205', 'KP-SE-205-04', 'STD-KP-046'),
  ('SE-205', 'KP-SE-205-04', 'STD-KP-047'),
  ('SE-205', 'KP-SE-205-05', 'STD-KP-048'),
  ('SE-205', 'KP-SE-205-05', 'STD-KP-049'),
  ('SE-205', 'KP-SE-205-06', 'STD-KP-050'),
  ('SE-205', 'KP-SE-205-06', 'STD-KP-051'),
  ('SE-205', 'KP-SE-205-07', 'STD-LINUX'),
  ('SE-205', 'KP-SE-205-07', 'STD-KP-052'),
  ('SE-206', 'KP-SE-206-01', 'STD-KP-053'),
  ('SE-206', 'KP-SE-206-01', 'STD-KP-054'),
  ('SE-206', 'KP-SE-206-02', 'STD-JAVA-TOOL'),
  ('SE-206', 'KP-SE-206-02', 'STD-KP-055'),
  ('SE-206', 'KP-SE-206-03', 'STD-KP-056'),
  ('SE-206', 'KP-SE-206-03', 'STD-KP-057'),
  ('SE-206', 'KP-SE-206-04', 'STD-KP-058'),
  ('SE-206', 'KP-SE-206-04', 'STD-KP-059'),
  ('SE-206', 'KP-SE-206-05', 'STD-KP-060'),
  ('SE-206', 'KP-SE-206-05', 'STD-KP-061'),
  ('SE-206', 'KP-SE-206-06', 'STD-KP-062'),
  ('SE-206', 'KP-SE-206-06', 'STD-KP-063'),
  ('SE-206', 'KP-SE-206-07', 'STD-UNIT-TEST'),
  ('SE-206', 'KP-SE-206-07', 'STD-KP-064'),
  ('AI-301', 'KP-AI-301-01', 'STD-KP-065'),
  ('AI-301', 'KP-AI-301-01', 'STD-KP-066'),
  ('AI-301', 'KP-AI-301-02', 'STD-KP-067'),
  ('AI-301', 'KP-AI-301-02', 'STD-KP-068'),
  ('AI-301', 'KP-AI-301-03', 'STD-ML'),
  ('AI-301', 'KP-AI-301-03', 'STD-KP-069'),
  ('AI-301', 'KP-AI-301-04', 'STD-KP-070'),
  ('AI-301', 'KP-AI-301-04', 'STD-KP-071'),
  ('AI-301', 'KP-AI-301-05', 'STD-KP-072'),
  ('AI-301', 'KP-AI-301-05', 'STD-KP-073'),
  ('AI-301', 'KP-AI-301-06', 'STD-KP-074'),
  ('AI-301', 'KP-AI-301-06', 'STD-KP-075'),
  ('AI-301', 'KP-AI-301-07', 'STD-KP-076'),
  ('AI-301', 'KP-AI-301-07', 'STD-KP-077'),
  ('AI-312', 'KP-AI-312-01', 'STD-KP-078'),
  ('AI-312', 'KP-AI-312-01', 'STD-KP-079'),
  ('AI-312', 'KP-AI-312-02', 'STD-KP-080'),
  ('AI-312', 'KP-AI-312-02', 'STD-KP-081'),
  ('AI-312', 'KP-AI-312-03', 'STD-KP-082'),
  ('AI-312', 'KP-AI-312-03', 'STD-KP-083'),
  ('AI-312', 'KP-AI-312-04', 'STD-KP-084'),
  ('AI-312', 'KP-AI-312-04', 'STD-KP-085'),
  ('AI-312', 'KP-AI-312-05', 'STD-KP-086'),
  ('AI-312', 'KP-AI-312-05', 'STD-KP-087'),
  ('AI-312', 'KP-AI-312-06', 'STD-KP-088'),
  ('AI-312', 'KP-AI-312-06', 'STD-KP-089'),
  ('AI-312', 'KP-AI-312-07', 'STD-KP-090'),
  ('AI-312', 'KP-AI-312-07', 'STD-KP-091'),
  ('DATA-302', 'KP-DATA-302-01', 'STD-DATA-GOVERNANCE'),
  ('DATA-302', 'KP-DATA-302-01', 'STD-KP-092'),
  ('DATA-302', 'KP-DATA-302-02', 'STD-KP-093'),
  ('DATA-302', 'KP-DATA-302-02', 'STD-KP-094'),
  ('DATA-302', 'KP-DATA-302-03', 'STD-KP-095'),
  ('DATA-302', 'KP-DATA-302-03', 'STD-KP-096'),
  ('DATA-302', 'KP-DATA-302-04', 'STD-KP-097'),
  ('DATA-302', 'KP-DATA-302-04', 'STD-KP-098'),
  ('DATA-302', 'KP-DATA-302-05', 'STD-KP-099'),
  ('DATA-302', 'KP-DATA-302-05', 'STD-KP-100'),
  ('DATA-302', 'KP-DATA-302-06', 'STD-KP-101'),
  ('DATA-302', 'KP-DATA-302-06', 'STD-KP-102'),
  ('DATA-302', 'KP-DATA-302-07', 'STD-KP-103'),
  ('DATA-302', 'KP-DATA-302-07', 'STD-KP-104'),
  ('SE-311', 'KP-SE-311-01', 'STD-DOCKER'),
  ('SE-311', 'KP-SE-311-01', 'STD-KP-105'),
  ('SE-311', 'KP-SE-311-02', 'STD-KP-106'),
  ('SE-311', 'KP-SE-311-02', 'STD-KP-107'),
  ('SE-311', 'KP-SE-311-03', 'STD-KP-108'),
  ('SE-311', 'KP-SE-311-03', 'STD-KP-109'),
  ('SE-311', 'KP-SE-311-04', 'STD-KP-110'),
  ('SE-311', 'KP-SE-311-04', 'STD-KP-111'),
  ('SE-311', 'KP-SE-311-05', 'STD-KP-112'),
  ('SE-311', 'KP-SE-311-05', 'STD-KP-113'),
  ('SE-311', 'KP-SE-311-06', 'STD-KP-114'),
  ('SE-311', 'KP-SE-311-06', 'STD-KP-115'),
  ('SE-311', 'KP-SE-311-07', 'STD-KP-116'),
  ('SE-311', 'KP-SE-311-07', 'STD-KP-117'),
  ('SE-P01', 'KP-SE-P01-01', 'STD-KP-118'),
  ('SE-P01', 'KP-SE-P01-01', 'STD-KP-119'),
  ('SE-P01', 'KP-SE-P01-02', 'STD-KP-120'),
  ('SE-P01', 'KP-SE-P01-02', 'STD-KP-121'),
  ('SE-P01', 'KP-SE-P01-03', 'STD-KP-122'),
  ('SE-P01', 'KP-SE-P01-03', 'STD-KP-123'),
  ('SE-P01', 'KP-SE-P01-04', 'STD-KP-124'),
  ('SE-P01', 'KP-SE-P01-04', 'STD-KP-125'),
  ('SE-P01', 'KP-SE-P01-05', 'STD-KP-126'),
  ('SE-P01', 'KP-SE-P01-05', 'STD-KP-127'),
  ('SE-P01', 'KP-SE-P01-06', 'STD-KP-128'),
  ('SE-P01', 'KP-SE-P01-06', 'STD-KP-129'),
  ('SE-P01', 'KP-SE-P01-07', 'STD-KP-130'),
  ('SE-P01', 'KP-SE-P01-07', 'STD-KP-131'),
  ('SE-P02', 'KP-SE-P02-01', 'STD-KP-132'),
  ('SE-P02', 'KP-SE-P02-01', 'STD-KP-133'),
  ('SE-P02', 'KP-SE-P02-02', 'STD-KP-134'),
  ('SE-P02', 'KP-SE-P02-02', 'STD-KP-135'),
  ('SE-P02', 'KP-SE-P02-03', 'STD-KP-136'),
  ('SE-P02', 'KP-SE-P02-03', 'STD-KP-137'),
  ('SE-P02', 'KP-SE-P02-04', 'STD-KP-138'),
  ('SE-P02', 'KP-SE-P02-04', 'STD-KP-139'),
  ('SE-P02', 'KP-SE-P02-05', 'STD-KP-140'),
  ('SE-P02', 'KP-SE-P02-05', 'STD-KP-141'),
  ('SE-P02', 'KP-SE-P02-06', 'STD-KP-142'),
  ('SE-P02', 'KP-SE-P02-06', 'STD-KP-143'),
  ('SE-P02', 'KP-SE-P02-07', 'STD-KP-144'),
  ('SE-P02', 'KP-SE-P02-07', 'STD-KP-145');

INSERT INTO `skill_point_tag_link` (`skill_point_id`, `tag_sync_id`)
SELECT sp.`id`, t.`id`
FROM `tmp_links` m
JOIN `course` c ON c.`course_code` = m.`course_code` AND c.`course_system_id` = @system_id
JOIN `skill_point` sp ON sp.`course_id` = c.`id` AND sp.`skill_point_code` = m.`skill_point_code`
JOIN `tag_sync` t ON t.`tag_kind` = 'STD' AND t.`tag_code` = m.`tag_code`
WHERE NOT EXISTS (
  SELECT 1 FROM `skill_point_tag_link` l
  WHERE l.`skill_point_id` = sp.`id` AND l.`tag_sync_id` = t.`id`
);

DROP TEMPORARY TABLE `tmp_links`;

-- 校验：每门课程 7 个技能点，每个技能点 2 个标签，全部标签全局唯一
SELECT c.`course_code`, COUNT(DISTINCT sp.`id`) AS points,
       COUNT(DISTINCT t.`tag_name`) AS tags
FROM `course` c
LEFT JOIN `skill_point` sp ON sp.`course_id` = c.`id`
LEFT JOIN `skill_point_tag_link` l ON l.`skill_point_id` = sp.`id`
LEFT JOIN `tag_sync` t ON t.`id` = l.`tag_sync_id` AND t.`tag_kind` = 'STD'
WHERE c.`course_system_id` = @system_id
  AND c.`course_code` IN ('SE-201','SE-202','SE-203','SE-204','SE-205','SE-206',
    'AI-301','AI-312','DATA-302','SE-311','SE-P01','SE-P02')
GROUP BY c.`course_code` ORDER BY c.`course_code`;

SELECT COUNT(*) AS duplicated_tag_count FROM (
  SELECT t.`tag_name` FROM `skill_point_tag_link` l
  JOIN `skill_point` sp ON sp.`id` = l.`skill_point_id`
  JOIN `course` c ON c.`id` = sp.`course_id`
  JOIN `tag_sync` t ON t.`id` = l.`tag_sync_id` AND t.`tag_kind` = 'STD'
  WHERE c.`course_system_id` = @system_id
    AND c.`course_code` IN ('SE-201','SE-202','SE-203','SE-204','SE-205','SE-206',
      'AI-301','AI-312','DATA-302','SE-311','SE-P01','SE-P02')
  GROUP BY t.`tag_name` HAVING COUNT(*) > 1
) d;
