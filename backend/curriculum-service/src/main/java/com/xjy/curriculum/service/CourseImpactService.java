package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseImpactMapper;
import com.xjy.curriculum.model.CourseImpactFactsVO;
import com.xjy.curriculum.model.CourseSystemRef;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

/**
 * 调整影响评估事实装配（方案 B）：最近课程体系的课程总数、技能点对齐课程数、附件数、资源完备课程数。
 * 未配置课程体系显式 404；仅统计，不推断学生/教师数据。
 * Implements: spec.md#REQ-50、AC-50（方案 B）；plan.md#3.2 `/internal/course/impact-facts`。
 */
@Service
public class CourseImpactService {

    private final CourseImpactMapper courseImpactMapper;

    public CourseImpactService(CourseImpactMapper courseImpactMapper) {
        this.courseImpactMapper = courseImpactMapper;
    }

    public CourseImpactFactsVO impactFacts() {
        CourseSystemRef system = courseImpactMapper.findLatestSystem();
        if (system == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "尚未配置课程体系");
        }
        long systemId = system.id();
        return new CourseImpactFactsVO(systemId, system.academicYear(), system.versionNo(),
                courseImpactMapper.countCourses(systemId),
                courseImpactMapper.countCoursesWithSkillPoint(systemId),
                courseImpactMapper.countAttachments(systemId),
                courseImpactMapper.countCoursesWithAttachment(systemId));
    }
}
