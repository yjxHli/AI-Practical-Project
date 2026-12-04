package com.xjy.data.model;

/**
 * 未映射标签列表项：原始/抽取标签原文保留，映射状态显式标记 UNMAPPED。
 * Implements: spec.md#REQ-08、AC-09、AC-10、INV-03；db-design.md#TABLE-19、TABLE-21、MapStatus。
 */
public record UnmappedTagVO(long jobTagId, long jobId, String tagName, String tagType,
                            String tagSource, String mapStatus) {
}
