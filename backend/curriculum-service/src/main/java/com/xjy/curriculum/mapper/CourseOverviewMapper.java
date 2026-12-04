package com.xjy.curriculum.mapper;

import com.xjy.curriculum.model.CatalogCount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 课程体系概览统计（TABLE-32/33/34/37/40）。
 * 知识图谱覆盖率分子/分母严格按 OPEN-07：产业标签交集 ÷ 产业标签总数。
 * Implements: spec.md#REQ-52、AC-52；plan.md#3.2 `/course-systems/{id}/overview`。
 */
@Mapper
public interface CourseOverviewMapper {

    @Select("SELECT COUNT(*) FROM course WHERE course_system_id = #{systemId}")
    long countCourses(@Param("systemId") long systemId);

    @Select("SELECT catalog, COUNT(*) AS count FROM course WHERE course_system_id = #{systemId}"
            + " GROUP BY catalog")
    List<CatalogCount> countCoursesByCatalog(@Param("systemId") long systemId);

    @Select("SELECT COUNT(*) FROM skill_point sp JOIN course c ON c.id = sp.course_id"
            + " WHERE c.course_system_id = #{systemId}")
    long countSkillPoints(@Param("systemId") long systemId);

    @Select("SELECT COUNT(*) FROM skill_point sp JOIN course c ON c.id = sp.course_id"
            + " JOIN course_system cs ON cs.id = c.course_system_id"
            + " WHERE c.course_system_id = #{systemId} AND sp.added_version = cs.version_no")
    long countNewSkillPointsInVersion(@Param("systemId") long systemId);

    @Select("SELECT COUNT(*) FROM update_hint WHERE is_pending_update = 1")
    long countPendingUpdateHints();

    @Select("SELECT COUNT(*) FROM update_hint WHERE is_pending_update = 1"
            + " AND high_priority_flag = 1")
    long countHighPriorityHints();

    @Select("SELECT COUNT(*) FROM tag_sync WHERE tag_kind = 'INDUSTRY'")
    long countIndustryTags();

    @Select("SELECT COUNT(DISTINCT l.tag_sync_id) FROM skill_point_tag_link l"
            + " JOIN skill_point sp ON sp.id = l.skill_point_id"
            + " JOIN course c ON c.id = sp.course_id"
            + " JOIN tag_sync t ON t.id = l.tag_sync_id"
            + " WHERE c.course_system_id = #{systemId} AND t.tag_kind = 'INDUSTRY'")
    long countCoveredIndustryTags(@Param("systemId") long systemId);
}
