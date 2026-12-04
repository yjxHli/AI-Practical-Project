package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 采集执行记录视图（v1.14 起执行记录并入 import_task，按 collect_task_id 查询）。
 * Implements: spec.md#REQ-75、AC-93；db-design.md#TABLE-12、INDEX-38。
 */
public record CollectExecutionVO(String taskCode, String collectStatus, Long fetchedBytes,
                                 Integer totalRecords, String errorMessage, LocalDateTime createdAt) {
}
