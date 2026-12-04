package com.xjy.curriculum.mapper;

import com.xjy.curriculum.model.CourseChangeLogCommand;
import com.xjy.curriculum.model.CourseSystemEntity;
import com.xjy.curriculum.model.CourseSystemVO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 课程体系与版本变更记录持久化（TABLE-32/39）。
 * Implements: db-design.md#TABLE-32/39；spec.md#REQ-16、AC-21。
 */
@Mapper
public interface CourseSystemMapper {

    @Insert("INSERT INTO course_system (major_name, academic_year, version_no, remark)"
            + " VALUES (#{majorName}, #{academicYear}, #{versionNo}, #{remark})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(CourseSystemEntity entity);

    @Update("UPDATE course_system SET major_name = #{majorName},"
            + " academic_year = #{academicYear}, version_no = #{versionNo}, remark = #{remark}"
            + " WHERE id = #{id}")
    int update(CourseSystemEntity entity);

    @Select("SELECT id, major_name AS majorName, academic_year AS academicYear,"
            + " version_no AS versionNo, remark FROM course_system WHERE id = #{id}")
    CourseSystemVO findById(@Param("id") long id);

    @Select("<script>"
            + "SELECT id, major_name AS majorName, academic_year AS academicYear,"
            + " version_no AS versionNo, remark FROM course_system"
            + "<where>"
            + "<if test='academicYear != null'> AND academic_year = #{academicYear}</if>"
            + "<if test='versionNo != null'> AND version_no = #{versionNo}</if>"
            + "</where>"
            + " ORDER BY academic_year DESC, version_no DESC, id DESC"
            + " LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<CourseSystemVO> list(@Param("academicYear") String academicYear,
                              @Param("versionNo") String versionNo,
                              @Param("offset") int offset,
                              @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) FROM course_system"
            + "<where>"
            + "<if test='academicYear != null'> AND academic_year = #{academicYear}</if>"
            + "<if test='versionNo != null'> AND version_no = #{versionNo}</if>"
            + "</where>"
            + "</script>")
    long count(@Param("academicYear") String academicYear,
               @Param("versionNo") String versionNo);

    @Select("SELECT id FROM course_system WHERE major_name = #{majorName}"
            + " AND academic_year = #{academicYear} AND version_no = #{versionNo}")
    Long findIdByUnique(@Param("majorName") String majorName,
                        @Param("academicYear") String academicYear,
                        @Param("versionNo") String versionNo);

    @Insert("INSERT INTO course_change_log"
            + " (ref_type, ref_id, change_type, change_summary, operator)"
            + " VALUES (#{refType}, #{refId}, #{changeType}, #{changeSummary}, #{operator})")
    int insertChangeLog(CourseChangeLogCommand command);
}
