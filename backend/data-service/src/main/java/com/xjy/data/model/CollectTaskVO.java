package com.xjy.data.model;

/**
 * 采集任务视图：配置项与启用状态（供采集任务列表/编辑回显）。
 * Implements: spec.md#REQ-75、AC-93；db-design.md#TABLE-41。
 */
public record CollectTaskVO(long id, String taskName, String sourceChannel, String sourceType,
                            String targetUrl, String frequency, boolean incremental,
                            boolean enabled, String createdBy) {
}
