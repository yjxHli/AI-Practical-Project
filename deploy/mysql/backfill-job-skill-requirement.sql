-- 2026-12-04 用户裁决：技能要求写入 job_record.skill_requirement，并回填历史数据。
-- 历史任务未保存技能要求原文，按 job_tag(tag_source=IMPORTED) 的去重标签名回填（可重复执行）。
UPDATE job_record j
JOIN (
    SELECT job_id, GROUP_CONCAT(DISTINCT tag_name ORDER BY tag_name SEPARATOR ';') AS skills
    FROM job_tag
    WHERE tag_source = 'IMPORTED'
    GROUP BY job_id
) t ON t.job_id = j.id
SET j.skill_requirement = t.skills
WHERE (j.skill_requirement IS NULL OR TRIM(j.skill_requirement) = '')
  AND t.skills IS NOT NULL
  AND t.skills <> '';
