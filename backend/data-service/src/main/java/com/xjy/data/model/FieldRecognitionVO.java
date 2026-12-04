package com.xjy.data.model;

import java.util.List;

/**
 * 字段识别说明视图：岗位名称识别、技能实体抽取、城市标准化三识别率，以及高风险字段人工确认提示。
 * Implements: spec.md#REQ-71、AC-82、ASM-17；plan.md#3.2 /imports/field-recognition、FieldRecognitionVO。
 */
public record FieldRecognitionVO(double jobNameRecognitionRate, double skillExtractionRate,
                                 double cityStandardizationRate, List<HighRiskField> highRiskFields) {

    /** 高风险字段提示（识别率低于阈值，需人工确认）。 */
    public record HighRiskField(String fieldName, double recognitionRate, String advice) {
    }
}
