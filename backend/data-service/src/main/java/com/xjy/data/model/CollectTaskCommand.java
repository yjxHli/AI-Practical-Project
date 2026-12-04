package com.xjy.data.model;

/**
 * 采集任务新增/修改命令：来源类型 TEMPLATE|FILE、频率 DAILY|WEEKLY|MONTHLY，文件拉取必须提供目标地址。
 * Implements: spec.md#REQ-75、AC-93；db-design.md#TABLE-41、CK-18。
 */
public record CollectTaskCommand(String taskName, String sourceChannel, String sourceType,
                                 String targetUrl, String frequency, Boolean incremental,
                                 Boolean enabled) {
}
