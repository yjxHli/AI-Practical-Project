package com.xjy.data.model;

/**
 * 评审操作命令：阶段序号、动作（APPROVE/REJECT）与评审意见（驳回必填）。
 * Implements: spec.md#REQ-49、AC-49；plan.md#3.2 `/suggestions/adjustment-window/review`。
 */
public record ReviewCommand(Integer stageOrder, String action, String opinion) {
}
