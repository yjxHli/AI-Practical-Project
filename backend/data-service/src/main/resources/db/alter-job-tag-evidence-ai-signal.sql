-- 抽取技能标签携带 JD 原文依据与 AI 相关信号（spec.md REQ-09、db-design TABLE-19）
-- 仅新增本次确认的两个字段，历史导入标签 evidence_text 为空、ai_signal 默认 0。
ALTER TABLE job_tag
    ADD COLUMN evidence_text VARCHAR(500) NULL COMMENT 'JD 原文依据（抽取标签）' AFTER tag_source,
    ADD COLUMN ai_signal TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'AI 相关信号（0/1）' AFTER evidence_text;
