-- A~G 来源表字段全量支持（db-design v1.20.0，spec v2.26 / plan v3.45）
-- 岗位侧新增 8 列（原文保留、可空），企业侧新增 3 列（企业维度、可空）。
ALTER TABLE job_record
    ADD COLUMN job_status VARCHAR(32) NULL COMMENT '职位状态（导入原文保留）' AFTER contact_phone,
    ADD COLUMN job_tags VARCHAR(500) NULL COMMENT '职位标签原文（结构化标签另入 job_tag）' AFTER job_status,
    ADD COLUMN department VARCHAR(128) NULL COMMENT '所属部门（导入原文保留）' AFTER job_tags,
    ADD COLUMN subordinate_count VARCHAR(64) NULL COMMENT '下属人数（导入原文保留）' AFTER department,
    ADD COLUMN related_company_name VARCHAR(255) NULL COMMENT '关联公司名称（导入原文保留）' AFTER subordinate_count,
    ADD COLUMN hr_agency_info VARCHAR(500) NULL COMMENT '人力资源机构信息（导入原文保留）' AFTER related_company_name,
    ADD COLUMN hr_agency_cert VARCHAR(255) NULL COMMENT '人力资源机构认证信息（导入原文保留）' AFTER hr_agency_info,
    ADD COLUMN agency_relation_cert VARCHAR(255) NULL COMMENT '代招关系认证（导入原文保留）' AFTER hr_agency_cert;

ALTER TABLE company
    ADD COLUMN company_intro TEXT NULL COMMENT '公司简介（导入原文保留）' AFTER industry,
    ADD COLUMN company_scale VARCHAR(64) NULL COMMENT '公司规模（导入原文保留）' AFTER company_intro,
    ADD COLUMN company_address VARCHAR(255) NULL COMMENT '公司地址（导入原文保留）' AFTER company_scale;
