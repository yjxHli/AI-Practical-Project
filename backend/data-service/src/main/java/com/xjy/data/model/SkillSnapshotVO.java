package com.xjy.data.model;

import java.util.List;

/**
 * 课程侧技能快照契约：课程技能点覆盖的标准技能标签 id 集合。
 * 标识=curriculum_db tag_sync(tag_kind=STD).source_tag_ref → data_db.std_skill_tag.id（LR-03），跨库无 Join。
 * Implements: plan.md#3.2 `/internal/course/skill-snapshot`；spec.md#REQ-15、AC-19。
 */
public record SkillSnapshotVO(
    List<Long> standardTagIds) {
}
