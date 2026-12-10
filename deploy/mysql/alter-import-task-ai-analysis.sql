-- 导入任务 AI 分析结果持久化（2026-12-05）
-- 目的：步骤 4 的 AI 分析结果在页面刷新/切换任务后仍可回显，避免重复调用大模型。
USE `data_db`;

ALTER TABLE `import_task`
  ADD COLUMN `ai_status` VARCHAR(16) NULL COMMENT 'AI 分析状态 OK/UNAVAILABLE' AFTER `model_version`,
  ADD COLUMN `ai_message` VARCHAR(300) NULL COMMENT 'AI 分析不可用原因（显式提示）' AFTER `ai_status`,
  ADD COLUMN `ai_analysis_json` JSON NULL COMMENT 'AI 分析结构化结果（摘要/技能点/新兴技能/置信度）' AFTER `ai_message`;
