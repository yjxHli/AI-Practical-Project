-- 示例数据：目标企业清单（target_company）与年度建设成果台账（achievement_ledger）。
-- 依据：2026-12-05 用户裁决“先用示例数据补齐目标企业清单 + 成果台账”。
-- 目标企业取自现有 company 表中的软数智云相关企业，便于覆盖率分子真实命中。
-- 本脚本可重复执行：target_company 依赖唯一键忽略重复；achievement 使用固定示例主键区间。

INSERT IGNORE INTO target_company (id, company_name, source_file, imported_at, imported_by) VALUES
(9001, '腾讯', '示例目标企业清单.xlsx', NOW(), 'system'),
(9002, '水滴公司', '示例目标企业清单.xlsx', NOW(), 'system'),
(9003, '光大科技', '示例目标企业清单.xlsx', NOW(), 'system'),
(9004, '中科软科技有限公司', '示例目标企业清单.xlsx', NOW(), 'system'),
(9005, '达观数据', '示例目标企业清单.xlsx', NOW(), 'system'),
(9006, '龙盈智达', '示例目标企业清单.xlsx', NOW(), 'system'),
(9007, '上海米居', '示例目标企业清单.xlsx', NOW(), 'system'),
(9008, '威士顿信息', '示例目标企业清单.xlsx', NOW(), 'system'),
(9009, '微步在线', '示例目标企业清单.xlsx', NOW(), 'system'),
(9010, '北京字节跳动', '示例目标企业清单.xlsx', NOW(), 'system'),
(9011, '华为技术有限公司', '示例目标企业清单.xlsx', NOW(), 'system'),
(9012, '51WORLD', '示例目标企业清单.xlsx', NOW(), 'system'),
(9013, '上海汇付天下', '示例目标企业清单.xlsx', NOW(), 'system'),
(9014, '博彦科技', '示例目标企业清单.xlsx', NOW(), 'system'),
(9015, '京东科技集团', '示例目标企业清单.xlsx', NOW(), 'system'),
(9016, '网易', '示例目标企业清单.xlsx', NOW(), 'system'),
(9017, '百度', '示例目标企业清单.xlsx', NOW(), 'system'),
(9018, '去哪儿网', '示例目标企业清单.xlsx', NOW(), 'system'),
(9019, '京东振世', '示例目标企业清单.xlsx', NOW(), 'system'),
(9020, '网达软件', '示例目标企业清单.xlsx', NOW(), 'system'),
(9021, '小米', '示例目标企业清单.xlsx', NOW(), 'system'),
(9022, '携程集团', '示例目标企业清单.xlsx', NOW(), 'system'),
(9023, '今日头条', '示例目标企业清单.xlsx', NOW(), 'system'),
(9024, '咪咕数字传媒有限公司', '示例目标企业清单.xlsx', NOW(), 'system'),
(9025, '苏州云智科技有限公司', '示例目标企业清单.xlsx', NOW(), 'system'),
(9026, '杭州数澜科技有限公司', '示例目标企业清单.xlsx', NOW(), 'system'),
(9027, '南京擎天科技有限公司', '示例目标企业清单.xlsx', NOW(), 'system'),
(9028, '上海智算信息技术有限公司', '示例目标企业清单.xlsx', NOW(), 'system'),
(9029, '合肥星图数据有限公司', '示例目标企业清单.xlsx', NOW(), 'system'),
(9030, '宁波舜宇智能科技有限公司', '示例目标企业清单.xlsx', NOW(), 'system');

INSERT IGNORE INTO achievement_ledger
(id, item_kind, `year`, category, achievement_name, yearly_completed, cumulative,
 responsible_org, progress_pct, ach_status) VALUES
(9101, 'ACHIEVEMENT', 2026, 'PROFESSION', '新增“人工智能应用”专业方向', 1, 1, '人工智能学院', 100.00, '已完成'),
(9102, 'ACHIEVEMENT', 2026, 'PROFESSION', '软件工程专业课程体系升级至 V3.2', 1, 3, '计算机与软件学院', 100.00, '已完成'),
(9103, 'ACHIEVEMENT', 2026, 'COURSE_CONTENT', '更新 12 门专业课程内容并发布 V3.2', 12, 30, '计算机与软件学院', 85.00, '进行中'),
(9104, 'ACHIEVEMENT', 2026, 'COURSE_CONTENT', '新增《大模型应用开发》课程', 1, 1, '人工智能学院', 100.00, '已完成'),
(9105, 'ACHIEVEMENT', 2026, 'SKILL_POINT', '补充知识技能点并关联产业技能标签', 86, 220, '课程委员会', 78.00, '进行中'),
(9106, 'ACHIEVEMENT', 2026, 'SKILL_POINT', '建设 AI 协同开发技能点库', 24, 24, '人工智能学院', 100.00, '已完成'),
(9107, 'ACHIEVEMENT', 2026, 'PRACTICE_PROJECT', '新增企业真实项目案例 8 个', 8, 18, '产教融合中心', 72.00, '进行中'),
(9108, 'ACHIEVEMENT', 2026, 'PRACTICE_PROJECT', '建设 RAG 工程实践项目', 1, 2, '人工智能学院', 100.00, '已完成'),
(9109, 'ACHIEVEMENT', 2026, 'TEACHING_RESOURCE', '建设课程资源包与实验环境', 16, 40, '教务处', 68.00, '进行中'),
(9110, 'ACHIEVEMENT', 2026, 'TEACHING_RESOURCE', '发布产业人才需求年度报告', 1, 3, '产业人才智库项目组', 100.00, '已完成'),

(9111, 'ACHIEVEMENT', 2025, 'PROFESSION', '优化软件工程专业人才培养方案', 1, 2, '计算机与软件学院', 100.00, '已完成'),
(9112, 'ACHIEVEMENT', 2025, 'COURSE_CONTENT', '完成 9 门课程内容迭代', 9, 18, '计算机与软件学院', 100.00, '已完成'),
(9113, 'ACHIEVEMENT', 2025, 'SKILL_POINT', '梳理并补齐核心课程知识技能点', 64, 134, '课程委员会', 100.00, '已完成'),
(9114, 'ACHIEVEMENT', 2025, 'PRACTICE_PROJECT', '落地企业联合实践项目 6 个', 6, 10, '产教融合中心', 100.00, '已完成'),
(9115, 'ACHIEVEMENT', 2025, 'TEACHING_RESOURCE', '建设在线课程资源 24 个', 24, 24, '教务处', 100.00, '已完成'),

(9116, 'ACHIEVEMENT', 2024, 'PROFESSION', '开展软件工程专业方向调研与论证', 1, 1, '计算机与软件学院', 100.00, '已完成'),
(9117, 'ACHIEVEMENT', 2024, 'COURSE_CONTENT', '完成 6 门课程教学大纲修订', 6, 9, '计算机与软件学院', 100.00, '已完成'),
(9118, 'ACHIEVEMENT', 2024, 'SKILL_POINT', '建立课程知识技能点初始目录', 40, 70, '课程委员会', 100.00, '已完成'),
(9119, 'ACHIEVEMENT', 2024, 'PRACTICE_PROJECT', '建设校内实训项目 4 个', 4, 4, '产教融合中心', 100.00, '已完成'),
(9120, 'ACHIEVEMENT', 2024, 'TEACHING_RESOURCE', '完成实验室与课程资源基础建设', 12, 12, '教务处', 100.00, '已完成');
