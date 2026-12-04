package com.xjy.data.service;

import com.xjy.data.client.CourseClient;
import com.xjy.data.model.CourseImpactFactsVO;
import com.xjy.data.model.ImpactVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 调整影响评估（方案 B）：影响课程数=课程体系课程总数、新增资源数=附件总数、
 * 技能点对齐度=有技能点课程÷课程总数、资源完备度=有附件课程÷课程总数；
 * 覆盖学生数/参与教师数无数据来源，显式 null；“查看汇总”跳转 /reports。
 * 课程事实不可用显式 503（UH-17）。
 * Implements: spec.md#REQ-50、AC-50；plan.md#3.2 `/suggestions/impact`。
 */
@Service
public class SuggestionImpactService {

    private static final String SUMMARY_PATH = "/reports";

    private final CourseClient courseClient;

    public SuggestionImpactService(CourseClient courseClient) {
        this.courseClient = courseClient;
    }

    public ImpactVO impact() {
        CourseImpactFactsVO facts;
        try {
            facts = courseClient.impactFacts();
        } catch (RuntimeException ex) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "课程影响事实不可用，无法评估调整影响");
        }
        if (facts == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "课程影响事实不可用，无法评估调整影响");
        }
        return new ImpactVO(facts.courseSystemId(), facts.academicYear(), facts.versionNo(),
                facts.courseTotal(), null, null, facts.attachmentTotal(),
                percent(facts.coursesWithSkillPoint(), facts.courseTotal()),
                percent(facts.coursesWithAttachment(), facts.courseTotal()), SUMMARY_PATH);
    }

    private static BigDecimal percent(long part, long total) {
        if (total <= 0) {
            return null;
        }
        return BigDecimal.valueOf(part * 100.0 / total).setScale(1, RoundingMode.HALF_UP);
    }
}
