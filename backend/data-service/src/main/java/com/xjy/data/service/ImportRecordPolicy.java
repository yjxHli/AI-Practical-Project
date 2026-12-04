package com.xjy.data.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 导入记录口径规则（临时表生成与分批处理共用，避免去重键口径漂移）。
 * Implements: spec.md#REQ-03（按批次去重）、REQ-05（判重口径）；plan.md#2.2 不变量。
 */
final class ImportRecordPolicy {

    /** 批内去重键：岗位名称 + 公司名称 + 工作城市（2026-12-04 用户裁决）。 */
    private static final List<String> DEDUPE_FIELDS =
            List.of("jobName", "companyName", "workLocation");

    private ImportRecordPolicy() {
    }

    /** 去重键；必填键缺失时返回 null（不参与去重，交由后续必填校验显式标记）。 */
    static String dedupeKey(Map<String, String> payload) {
        List<String> values = new ArrayList<>(DEDUPE_FIELDS.size());
        for (String field : DEDUPE_FIELDS) {
            String value = payload.getOrDefault(field, "");
            if (value.isEmpty()) {
                return null;
            }
            values.add(value);
        }
        return String.join("\u0001", values);
    }
}
