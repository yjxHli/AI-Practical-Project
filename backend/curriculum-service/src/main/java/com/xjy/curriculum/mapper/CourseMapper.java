package com.xjy.curriculum.mapper;

import com.xjy.curriculum.model.CourseEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 课程持久化（TABLE-33 course）。
 * Implements: db-design.md#TABLE-33；spec.md#REQ-17、AC-22。
 */
@Mapper
public interface CourseMapper {

    @Insert("INSERT INTO course (course_system_id, course_name, course_code, catalog, semester,"
            + " credits, hours, owner, positioning_goal, syllabus_json)"
            + " VALUES (#{courseSystemId}, #{courseName}, #{courseCode}, #{catalog}, #{semester},"
            + " #{credits}, #{hours}, #{owner}, #{positioningGoal}, #{syllabusJson})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(CourseEntity entity);

    @Update("UPDATE course SET course_name = #{courseName}, course_code = #{courseCode},"
            + " catalog = #{catalog}, semester = #{semester}, credits = #{credits},"
            + " hours = #{hours}, owner = #{owner}, positioning_goal = #{positioningGoal},"
            + " syllabus_json = #{syllabusJson} WHERE id = #{id}")
    int update(CourseEntity entity);

    @Select("SELECT id, course_system_id, course_name, course_code, catalog, semester, credits,"
            + " hours, owner, positioning_goal, syllabus_json FROM course WHERE id = #{id}")
    CourseEntity findById(@Param("id") long id);

    @Select("<script>"
            + "SELECT id, course_system_id, course_name, course_code, catalog, semester, credits,"
            + " hours, owner, positioning_goal, syllabus_json FROM course"
            + " WHERE course_system_id = #{systemId}"
            + "<if test='catalog != null'> AND catalog = #{catalog}</if>"
            + "<if test='keyword != null'> AND (course_name LIKE CONCAT('%', #{keyword}, '%')"
            + " OR course_code LIKE CONCAT('%', #{keyword}, '%'))</if>"
            + " ORDER BY FIELD(catalog, 'CORE', 'DIRECTION', 'PRACTICE'), course_code, id"
            + " LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<CourseEntity> list(@Param("systemId") long systemId,
                            @Param("catalog") String catalog,
                            @Param("keyword") String keyword,
                            @Param("offset") int offset,
                            @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) FROM course WHERE course_system_id = #{systemId}"
            + "<if test='catalog != null'> AND catalog = #{catalog}</if>"
            + "<if test='keyword != null'> AND (course_name LIKE CONCAT('%', #{keyword}, '%')"
            + " OR course_code LIKE CONCAT('%', #{keyword}, '%'))</if>"
            + "</script>")
    long count(@Param("systemId") long systemId,
               @Param("catalog") String catalog,
               @Param("keyword") String keyword);

    @Select("SELECT id FROM course WHERE course_system_id = #{systemId}"
            + " AND course_code = #{courseCode}")
    Long findIdByCode(@Param("systemId") long systemId,
                      @Param("courseCode") String courseCode);
}
