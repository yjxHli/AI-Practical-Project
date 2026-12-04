package com.xjy.data.model;

/**
 * 标准技能标签新增/修改命令：类型受 CK-08 约束，状态启用/停用保存即生效（无审核流程）。
 * Implements: spec.md#REQ-07、AC-08；db-design.md#TABLE-20、CK-08。
 */
public record SkillTagCommand(String tagCode, String tagName, String tagType,
                              String category, String status) {
}
