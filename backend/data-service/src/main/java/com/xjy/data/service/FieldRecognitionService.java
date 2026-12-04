package com.xjy.data.service;

import com.xjy.data.mapper.FieldRecognitionMapper;
import com.xjy.data.model.FieldRecognitionVO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 字段识别说明：三识别率（岗位名称识别/技能实体抽取/城市标准化）与高风险字段人工确认提示。
 * 统计口径：分母=正式表 job_record 全部记录；识别率低于 90% 视为高风险，显式提示人工确认（ASM-17）。
 * Implements: spec.md#REQ-71、AC-82、ASM-17；plan.md#3.2 /imports/field-recognition。
 */
@Service
public class FieldRecognitionService {

    static final double HIGH_RISK_THRESHOLD = 90.0;
    private static final String HIGH_RISK_ADVICE = "识别率低于 90%，请在字段映射确认环节人工确认";

    private final FieldRecognitionMapper fieldRecognitionMapper;

    public FieldRecognitionService(FieldRecognitionMapper fieldRecognitionMapper) {
        this.fieldRecognitionMapper = fieldRecognitionMapper;
    }

    public FieldRecognitionVO recognition() {
        long total = fieldRecognitionMapper.countFormalRecords();
        double jobNameRate = rate(fieldRecognitionMapper.countJobNameRecognized(), total);
        double skillRate = rate(fieldRecognitionMapper.countSkillExtracted(), total);
        double cityRate = rate(fieldRecognitionMapper.countCityStandardized(), total);

        List<FieldRecognitionVO.HighRiskField> highRiskFields = new ArrayList<>();
        addIfHighRisk(highRiskFields, "岗位名称识别", jobNameRate);
        addIfHighRisk(highRiskFields, "技能实体抽取", skillRate);
        addIfHighRisk(highRiskFields, "城市标准化", cityRate);
        return new FieldRecognitionVO(jobNameRate, skillRate, cityRate, highRiskFields);
    }

    private static void addIfHighRisk(List<FieldRecognitionVO.HighRiskField> target,
                                      String fieldName, double rate) {
        if (rate < HIGH_RISK_THRESHOLD) {
            target.add(new FieldRecognitionVO.HighRiskField(fieldName, rate, HIGH_RISK_ADVICE));
        }
    }

    /** 百分比保留 1 位小数；分母为 0 时显式返回 0.0（不伪造成功率）。 */
    private static double rate(long part, long total) {
        if (total <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(part * 100.0 / total)
                .setScale(1, RoundingMode.HALF_UP)
                .doubleValue();
    }
}
