package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 标签合并持久化：映射重指向保留标签、被合并标签停用、合并版本记录。
 * Implements: spec.md#REQ-07、AC-67、ASM-03；db-design.md#TABLE-20、TABLE-21、TABLE-22、REL-09。
 */
@Mapper
public interface TagMergeMapper {

    /** 被合并标签的映射统一指向保留标签（映射生效即热度/岗位匹配口径随之变化）。 */
    @Update("<script>"
            + "UPDATE tag_mapping SET std_tag_id = #{keepTagId}, map_status = 'MAPPED'"
            + " WHERE std_tag_id IN "
            + "<foreach collection='mergedTagIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    int redirectMappings(@Param("mergedTagIds") List<Long> mergedTagIds,
                         @Param("keepTagId") long keepTagId);

    /** 被合并标签停用（本期标签无删除，仅停用；避免后续抽取再映射到已合并标签）。 */
    @Update("<script>"
            + "UPDATE std_skill_tag SET status = 'DISABLED' WHERE id IN "
            + "<foreach collection='mergedTagIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    int disableTags(@Param("mergedTagIds") List<Long> mergedTagIds);

    /** 记录一次合并版本（每个被合并标签一行，可追溯被合并→保留指向）。 */
    @Insert("INSERT INTO tag_change_log (change_type, tag_id, merged_from_tag_id,"
            + " merged_to_tag_id, operator)"
            + " VALUES (#{changeType}, #{tagId}, #{mergedFromTagId}, #{keepTagId}, #{operator})")
    int insertMergeLog(@Param("changeType") String changeType, @Param("tagId") long tagId,
                       @Param("mergedFromTagId") long mergedFromTagId,
                       @Param("keepTagId") long keepTagId,
                       @Param("operator") String operator);
}
