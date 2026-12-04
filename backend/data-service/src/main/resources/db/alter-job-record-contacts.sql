-- 多来源表导入：D 表联系人/联系电话入库（db-design v1.17.0）
-- 仅新增本次确认的两个字段；district/work_address/benefits 已在既有表结构中定义。
ALTER TABLE job_record
    ADD COLUMN contact_name VARCHAR(64) NULL COMMENT '联系人（导入原文保留）' AFTER benefits,
    ADD COLUMN contact_phone VARCHAR(32) NULL COMMENT '联系电话（导入原文保留）' AFTER contact_name;
