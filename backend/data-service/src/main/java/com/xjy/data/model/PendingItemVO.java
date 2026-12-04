package com.xjy.data.model;

import java.util.List;

/**
 * 标签待处理事项（来自 tag_change_log 的 SUGGESTION 行）：
 * 同义词合并建议（keepTagId/mergedTagIds）或低热度清理提醒（lowHeatTagIds）。
 * 名称字段由服务层按标签 ID 回填，便于管理页直接展示（缺失时回退为 ID 字符串）。
 * Implements: spec.md#REQ-07；db-design.md#TABLE-22、PendingItemType、PendingItemStatus。
 */
public record PendingItemVO(long id, String itemType, Long keepTagId, List<Long> mergedTagIds,
                            List<Long> lowHeatTagIds, String itemStatus, String keepTagName,
                            List<String> mergedTagNames, List<String> lowHeatTagNames) {
}
