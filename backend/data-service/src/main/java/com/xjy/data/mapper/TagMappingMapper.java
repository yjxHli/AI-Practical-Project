package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 标签映射与校正持久化（tag_mapping 只改映射，不改 job_tag 原文，INV-03）。
 * Implements: spec.md#REQ-08、AC-09、AC-10、INV-03；
 * db-design.md#TABLE-19、TABLE-21、TABLE-22、MapMethod、MapStatus。
 */
@Mapper
public interface TagMappingMapper {

    /** 未映射标签列表（映射状态显式 UNMAPPED，附带原始/抽取标签原文与来源）。 */
    @Select("SELECT tm.job_tag_id AS jobTagId, jt.job_id AS jobId, jt.tag_name AS tagName,"
            + " jt.tag_type AS tagType, jt.tag_source AS tagSource"
            + " FROM tag_mapping tm JOIN job_tag jt ON jt.id = tm.job_tag_id"
            + " WHERE tm.map_status = 'UNMAPPED' ORDER BY tm.job_tag_id ASC")
    List<UnmappedRow> findUnmapped();

    @Select("SELECT tm.job_tag_id AS jobTagId, tm.std_tag_id AS stdTagId,"
            + " tm.map_status AS mapStatus, tm.map_method AS mapMethod, jt.tag_name AS tagName"
            + " FROM tag_mapping tm JOIN job_tag jt ON jt.id = tm.job_tag_id"
            + " WHERE tm.job_tag_id = #{jobTagId}")
    MappingRow findMappingByJobTagId(@Param("jobTagId") long jobTagId);

    /** 人工校正：结果为准（MAPPED/MANUAL），记录校正人与校正时间。 */
    @Update("UPDATE tag_mapping SET std_tag_id = #{standardTagId}, map_status = 'MAPPED',"
            + " map_method = 'MANUAL', corrected_by = #{operator}, corrected_at = CURRENT_TIMESTAMP"
            + " WHERE job_tag_id = #{jobTagId}")
    int correctMapping(@Param("jobTagId") long jobTagId,
                       @Param("standardTagId") long standardTagId,
                       @Param("operator") String operator);

    /** 校正留痕（tag_change_log 的修改记录，payload_json 保留校正前后映射）。 */
    @Insert("INSERT INTO tag_change_log (change_type, tag_id, payload_json, operator)"
            + " VALUES ('修改', #{tagId}, #{payloadJson}, #{operator})")
    int insertCorrectionLog(@Param("tagId") long tagId, @Param("payloadJson") String payloadJson,
                            @Param("operator") String operator);

    record UnmappedRow(long jobTagId, long jobId, String tagName, String tagType,
                       String tagSource) {
    }

    record MappingRow(long jobTagId, Long stdTagId, String mapStatus, String mapMethod,
                      String tagName) {
    }
}
