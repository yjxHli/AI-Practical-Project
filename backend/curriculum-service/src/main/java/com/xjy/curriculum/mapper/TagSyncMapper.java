package com.xjy.curriculum.mapper;

import com.xjy.curriculum.model.TagSyncEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 技能标签同步副本与技能点标签链持久化（TABLE-35/37）。
 * 合并事件重指向：先写入保留标签链（忽略重复），再删除被合并标签链与副本。
 * Implements: spec.md#REQ-53、AC-53、ASM-03；db-design.md#TABLE-35/37、UQ-13。
 */
@Mapper
public interface TagSyncMapper {

    @Select("SELECT id, tag_kind, source_tag_ref, tag_code, tag_name, tag_type, synced_at"
            + " FROM tag_sync WHERE tag_kind = #{tagKind} AND source_tag_ref = #{sourceTagRef}")
    TagSyncEntity findByKindAndRef(@Param("tagKind") String tagKind,
                                   @Param("sourceTagRef") String sourceTagRef);

    @Select("SELECT id, tag_kind, source_tag_ref, tag_code, tag_name, tag_type, synced_at"
            + " FROM tag_sync WHERE tag_kind = #{tagKind} ORDER BY tag_name, id")
    List<TagSyncEntity> listByKind(@Param("tagKind") String tagKind);

    @Insert("INSERT INTO tag_sync (tag_kind, source_tag_ref, tag_code, tag_name, tag_type,"
            + " synced_at) VALUES (#{tagKind}, #{sourceTagRef}, #{tagCode}, #{tagName}, #{tagType},"
            + " #{syncedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(TagSyncEntity entity);

    @Update("UPDATE tag_sync SET tag_code = #{tagCode}, tag_name = #{tagName},"
            + " tag_type = #{tagType}, synced_at = #{syncedAt} WHERE id = #{id}")
    int update(TagSyncEntity entity);

    @Select("<script>SELECT id, source_tag_ref, tag_name, tag_type FROM tag_sync"
            + " WHERE tag_kind = #{tagKind} AND source_tag_ref IN"
            + " <foreach collection='refs' item='ref' open='(' separator=',' close=')'>#{ref}</foreach>"
            + "</script>")
    List<TagSyncEntity> listByKindAndRefs(@Param("tagKind") String tagKind,
                                          @Param("refs") List<String> refs);

    @Select("<script>SELECT skill_point_id AS skillPointId, tag_sync_id AS tagSyncId"
            + " FROM skill_point_tag_link WHERE tag_sync_id IN"
            + " <foreach collection='tagSyncIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    List<TagLink> listLinksByTagSyncIds(@Param("tagSyncIds") List<Long> tagSyncIds);

    @Insert("INSERT IGNORE INTO skill_point_tag_link (skill_point_id, tag_sync_id)"
            + " VALUES (#{skillPointId}, #{tagSyncId})")
    int insertLinkIgnore(@Param("skillPointId") long skillPointId,
                         @Param("tagSyncId") long tagSyncId);

    @Delete("DELETE FROM skill_point_tag_link WHERE skill_point_id = #{skillPointId}"
            + " AND tag_sync_id = #{tagSyncId}")
    int deleteLink(@Param("skillPointId") long skillPointId,
                   @Param("tagSyncId") long tagSyncId);

    @Delete("<script>DELETE FROM tag_sync WHERE id IN"
            + " <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    int deleteByIds(@Param("ids") List<Long> ids);

    /** 产业标签课程覆盖：每个标签被多少个技能点关联（未覆盖返回 0）。 */
    @Select("SELECT t.source_tag_ref AS sourceTagRef, COUNT(DISTINCT l.skill_point_id)"
            + " AS coveredCount FROM tag_sync t"
            + " LEFT JOIN skill_point_tag_link l ON l.tag_sync_id = t.id"
            + " WHERE t.tag_kind = 'INDUSTRY' GROUP BY t.source_tag_ref")
    List<TagCoverage> listIndustryCoverage();

    /** 技能点标签链行（合并重指向用）。 */
    record TagLink(long skillPointId, long tagSyncId) {
    }

    /** 产业标签覆盖行。 */
    record TagCoverage(String sourceTagRef, long coveredCount) {
    }
}
