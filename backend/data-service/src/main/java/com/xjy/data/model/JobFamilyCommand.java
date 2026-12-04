package com.xjy.data.model;

/**
 * 岗位族人工校正命令：jobFamily 取固定 4 类编码 SOFTWARE_RD/DATA_AI/TEST_OPS/PRODUCT_DESIGN。
 * Implements: spec.md#REQ-11、AC-13；plan.md#3.2 /api/v1/data/records/{id}/job-family。
 */
public record JobFamilyCommand(String jobFamily) {
}
