-- 技能点“本版新增”标记：记录技能点首次加入的课程体系版本号。
-- 历史数据按所属课程体系的当前版本回填（无法区分更早版本，统一视为本版）。
ALTER TABLE skill_point ADD COLUMN added_version VARCHAR(32) DEFAULT NULL;

UPDATE skill_point sp
JOIN course c ON c.id = sp.course_id
JOIN course_system cs ON cs.id = c.course_system_id
SET sp.added_version = cs.version_no
WHERE sp.added_version IS NULL;
