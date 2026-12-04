package com.xjy.data.model;

/**
 * 导出文件流载荷：文件名、Content-Type 与文件字节。
 * Implements: spec.md#REQ-73；plan.md#3.2 报告导出（服务端生成文件流，AD-12）。
 */
public record ExportFile(String fileName, String contentType, byte[] content) {
}
