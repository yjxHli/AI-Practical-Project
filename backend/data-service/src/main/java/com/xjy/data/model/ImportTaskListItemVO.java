package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 导入任务列表项（任务列表与搜索：文件/时间/记录数/状态）。
 * Implements: spec.md#REQ-55、AC-58；plan.md#3.2 GET /api/v1/imports/tasks。
 */
public record ImportTaskListItemVO(long id, String taskCode, String fileName, int totalRecords,
                                   String status, LocalDateTime createdAt) {
}
