package com.xjy.data.model;

import java.util.Map;

/**
 * 异常（废弃）临时记录视图：行号、校验状态、错误原因与脱敏后的标准字段。
 * Implements: plan.md#3.2 /imports/tasks/{id}/abnormal-records；spec.md#REQ-05、INV-08。
 */
public record StagingRecordVO(Integer rowNo, String validationStatus, String errorDetail,
                              Map<String, String> fields) {
}
