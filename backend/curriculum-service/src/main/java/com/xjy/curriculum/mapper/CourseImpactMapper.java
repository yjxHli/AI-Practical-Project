package com.xjy.curriculum.mapper;

import com.xjy.curriculum.model.CourseSystemRef;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 调整影响评估聚合查询（课程侧只读）。
 * Implements: spec.md#REQ-50、AC-50（方案 B）；plan.md#3.2 `/internal/course/impact-facts`。
 */
@Mapper
public interface CourseImpactMapper {

    @Select("SELECT id, academic_year AS academicYear, version_no AS versionNo"
            + " FROM course_system ORDER BY id DESC LIMIT 1")
    CourseSystemRef findLatestSystem();

    @Select("SELECT COUNT(*) FROM course WHERE course_system_id = #{systemId}")
    long countCourses(@Param("systemId") long systemId);

    @Select("SELECT COUNT(DISTINCT c.id) FROM course c"
            + " JOIN skill_point sp ON sp.course_id = c.id WHERE c.course_system_id = #{systemId}")
    long countCoursesWithSkillPoint(@Param("systemId") long systemId);

    @Select("SELECT COUNT(*) FROM course_attachment a"
            + " JOIN course c ON c.id = a.course_id WHERE c.course_system_id = #{systemId}")
    long countAttachments(@Param("systemId") long systemId);

    @Select("SELECT COUNT(DISTINCT a.course_id) FROM course_attachment a"
            + " JOIN course c ON c.id = a.course_id WHERE c.course_system_id = #{systemId}")
    long countCoursesWithAttachment(@Param("systemId") long systemId);
}
