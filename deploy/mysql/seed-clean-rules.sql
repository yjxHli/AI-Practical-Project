-- 开发环境内置清洗规则：去空 / 去重 / 异常值处理 / 格式归一（spec.md#REQ-76）。
-- 幂等：按 rule_code 判重，重复执行不会产生重复规则。
USE `data_db`;

INSERT INTO `clean_rule` (`rule_code`, `rule_name`, `enabled`, `params`)
SELECT 'TRIM', '去空', 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `clean_rule` WHERE `rule_code` = 'TRIM');

INSERT INTO `clean_rule` (`rule_code`, `rule_name`, `enabled`, `params`)
SELECT 'DEDUP', '去重', 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `clean_rule` WHERE `rule_code` = 'DEDUP');

INSERT INTO `clean_rule` (`rule_code`, `rule_name`, `enabled`, `params`)
SELECT 'OUTLIER', '异常值处理', 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `clean_rule` WHERE `rule_code` = 'OUTLIER');

INSERT INTO `clean_rule` (`rule_code`, `rule_name`, `enabled`, `params`)
SELECT 'NORMALIZE', '格式归一', 1, NULL FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `clean_rule` WHERE `rule_code` = 'NORMALIZE');
