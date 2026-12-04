package com.xjy.curriculum.mapper;

import com.xjy.curriculum.model.SkillPointEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 知识技能点与技能标签关联持久化（TABLE-34/37）。
 * 写入 skill_point_tag_link 即完成知识图谱对齐（C-12）。
 * Implements: spec.md#REQ-18、AC-23；db-design.md#TABLE-34/37。
 */
@Mapper
public interface SkillPointMapper {

    @Insert("INSERT INTO skill_point (course_id, skill_point_code, module_name, point_name,"
            + " ability_goal, bloom_level, added_version)"
            + " SELECT #{courseId}, #{skillPointCode}, #{moduleName}, #{pointName},"
            + " #{abilityGoal}, #{bloomLevel}, cs.version_no"
            + " FROM course c JOIN course_system cs ON cs.id = c.course_system_id"
            + " WHERE c.id = #{courseId}")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(SkillPointEntity entity);

    @Update("UPDATE skill_point SET skill_point_code = #{skillPointCode},"
            + " module_name = #{moduleName}, point_name = #{pointName},"
            + " ability_goal = #{abilityGoal}, bloom_level = #{bloomLevel} WHERE id = #{id}")
    int update(SkillPointEntity entity);

    @Select("SELECT id, course_id, skill_point_code, module_name, point_name, ability_goal,"
            + " bloom_level FROM skill_point WHERE id = #{id}")
    SkillPointEntity findById(@Param("id") long id);

    @Select("SELECT id, course_id, skill_point_code, module_name, point_name, ability_goal,"
            + " bloom_level FROM skill_point WHERE course_id = #{courseId}"
            + " ORDER BY module_name, skill_point_code, id")
    List<SkillPointEntity> listByCourse(@Param("courseId") long courseId);

    @Select("SELECT id FROM skill_point WHERE course_id = #{courseId}"
            + " AND skill_point_code = #{skillPointCode}")
    Long findIdByCode(@Param("courseId") long courseId,
                      @Param("skillPointCode") String skillPointCode);

    @Select("<script>SELECT COUNT(*) FROM tag_sync WHERE id IN"
            + " <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    long countTagSyncByIds(@Param("ids") List<Long> ids);

    @Delete("DELETE FROM skill_point_tag_link WHERE skill_point_id = #{skillPointId}")
    int deleteTagLinks(@Param("skillPointId") long skillPointId);

    @Insert("INSERT INTO skill_point_tag_link (skill_point_id, tag_sync_id)"
            + " VALUES (#{skillPointId}, #{tagSyncId})")
    int insertTagLink(@Param("skillPointId") long skillPointId,
                      @Param("tagSyncId") long tagSyncId);

    @Select("SELECT tag_sync_id FROM skill_point_tag_link WHERE skill_point_id = #{skillPointId}"
            + " ORDER BY tag_sync_id")
    List<Long> findTagSyncIds(@Param("skillPointId") long skillPointId);

    /** 技能点关联标签明细（名称/类型），供知识点表格直接展示。 */
    @Select("SELECT t.id, t.tag_name, t.tag_type FROM tag_sync t"
            + " JOIN skill_point_tag_link l ON l.tag_sync_id = t.id"
            + " WHERE l.skill_point_id = #{skillPointId} ORDER BY t.id")
    @org.apache.ibatis.annotations.ConstructorArgs({
            @org.apache.ibatis.annotations.Arg(column = "id", javaType = Long.class),
            @org.apache.ibatis.annotations.Arg(column = "tag_name", javaType = String.class),
            @org.apache.ibatis.annotations.Arg(column = "tag_type", javaType = String.class)
    })
    List<com.xjy.curriculum.model.SkillPointVO.TagRef> findTags(
            @Param("skillPointId") long skillPointId);
}
