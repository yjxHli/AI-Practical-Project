package com.xjy.curriculum.model;

import java.util.List;

/**
 * 课程侧技能快照：课程技能点覆盖的标准技能标签 id 集合（供 data-service 紧缺双向/覆盖率）。
 * 标识=tag_sync(tag_kind=STD).source_tag_ref → data_db.std_skill_tag.id（LR-03），跨库无 Join。
 * Implements: plan.md#3.2 `/internal/course/skill-snapshot`；spec.md#REQ-15、AC-19。
 */
public record SkillSnapshotVO(
    List<Long> standardTagIds) {
}
