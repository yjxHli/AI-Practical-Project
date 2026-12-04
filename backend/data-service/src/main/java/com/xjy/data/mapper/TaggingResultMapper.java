package com.xjy.data.mapper;

import com.xjy.data.model.JobTagEntity;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 打标回执落位 Mapper：job_record 标注状态/岗位族/AI 协同、job_tag/tag_mapping 抽取标签、
 * company 软数智云企业标记（INV-03 只增、INV-04 无人工修正入口）。
 * Implements: spec.md#REQ-56、REQ-08、REQ-09、REQ-11、AC-57、INV-03/04/09；
 * db-design.md#TABLE-16、TABLE-18~21。
 */
@Mapper
public interface TaggingResultMapper {

    @Select("SELECT id, task_id, job_family, labeling_status, duplicate_flag FROM job_record"
            + " WHERE id = #{id}")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "task_id", javaType = Long.class),
            @Arg(column = "job_family", javaType = String.class),
            @Arg(column = "labeling_status", javaType = String.class),
            @Arg(column = "duplicate_flag", javaType = Boolean.class)
    })
    JobRow findJob(@Param("id") long id);

    /** 标注完成：岗位族仅在未打标时写入（保留人工校正结果，AC-13）；AI 协同标记按 CK-15 回写。 */
    @Update("UPDATE job_record SET labeling_status = 'COMPLETED',"
            + " job_family = COALESCE(job_family, #{jobFamily}),"
            + " ai_collab_flag = #{aiCollabFlag}, ai_collab_type = #{aiCollabType}"
            + " WHERE id = #{id}")
    int markCompleted(@Param("id") long id, @Param("jobFamily") String jobFamily,
                      @Param("aiCollabFlag") int aiCollabFlag,
                      @Param("aiCollabType") String aiCollabType);

    @Update("UPDATE job_record SET labeling_status = 'FAILED' WHERE id = #{id}")
    int markFailed(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM job_tag WHERE job_id = #{jobId}"
            + " AND tag_name = #{tagName} AND tag_type = #{tagType} AND tag_source = 'EXTRACTED'")
    int countExtractedTag(@Param("jobId") long jobId, @Param("tagName") String tagName,
                          @Param("tagType") String tagType);

    @Insert("INSERT INTO job_tag (job_id, tag_name, tag_type, tag_source,"
            + " evidence_text, ai_signal)"
            + " VALUES (#{jobId}, #{tagName}, #{tagType}, #{tagSource},"
            + " #{evidenceText}, #{aiSignal})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertJobTag(JobTagEntity tag);

    /** 导入原始标签幂等判定：同岗位同标签名同类型同来源已存在则跳过。 */
    @Select("SELECT COUNT(*) FROM job_tag WHERE job_id = #{jobId}"
            + " AND tag_name = #{tagName} AND tag_type = #{tagType} AND tag_source = 'IMPORTED'")
    int countImportedTag(@Param("jobId") long jobId, @Param("tagName") String tagName,
                        @Param("tagType") String tagType);

    @Select("SELECT id FROM std_skill_tag WHERE tag_name = #{tagName}"
            + " AND tag_type = #{tagType} AND status = 'ACTIVE' LIMIT 1")
    Long findStdTagId(@Param("tagName") String tagName, @Param("tagType") String tagType);

    /** 启用中的标准技能标签（近似匹配候选集）。 */
    @Select("SELECT id, tag_name, tag_type FROM std_skill_tag WHERE status = 'ACTIVE'")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "tag_name", javaType = String.class),
            @Arg(column = "tag_type", javaType = String.class)
    })
    List<StdTagRow> listActiveStdTags();

    @Insert("INSERT INTO tag_mapping (job_tag_id, std_tag_id, map_status, map_method)"
            + " VALUES (#{jobTagId}, #{stdTagId}, #{mapStatus}, #{mapMethod})")
    int insertTagMapping(@Param("jobTagId") Long jobTagId, @Param("stdTagId") Long stdTagId,
                         @Param("mapStatus") String mapStatus, @Param("mapMethod") String mapMethod);

    /** 导入原始标签映射：精确/近似匹配，未命中显式 UNMAPPED。 */
    @Insert("INSERT INTO tag_mapping (job_tag_id, std_tag_id, map_status, map_method)"
            + " VALUES (#{jobTagId}, #{stdTagId}, #{mapStatus}, #{mapMethod})")
    int insertImportedTagMapping(@Param("jobTagId") Long jobTagId,
                                 @Param("stdTagId") Long stdTagId,
                                 @Param("mapStatus") String mapStatus,
                                 @Param("mapMethod") String mapMethod);

    @Update("UPDATE company SET soft_digital_cloud_flag = #{aiFlag} WHERE id = #{companyId}")
    int updateSoftDigitalCloudFlag(@Param("companyId") long companyId,
                                   @Param("aiFlag") int aiFlag);

    /** 打标任务下发快照：按导入批次取待打标岗位记录（重复记录复用首条标签，不再调用模型）。 */
    @Select("SELECT id, company_id, company_name, job_name, job_text FROM job_record"
            + " WHERE task_id = #{taskId} AND discard_flag = 0 AND duplicate_flag = 0 ORDER BY id")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "company_id", javaType = Long.class),
            @Arg(column = "company_name", javaType = String.class),
            @Arg(column = "job_name", javaType = String.class),
            @Arg(column = "job_text", javaType = String.class)
    })
    List<TaggingRecordRow> listTaggingRecords(@Param("taskId") long taskId);

    /** 手工补录打标快照：按记录主键取岗位记录。 */
    @Select("<script>SELECT id, company_id, company_name, job_name, job_text FROM job_record"
            + " WHERE id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}"
            + "</foreach> ORDER BY id</script>")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "company_id", javaType = Long.class),
            @Arg(column = "company_name", javaType = String.class),
            @Arg(column = "job_name", javaType = String.class),
            @Arg(column = "job_text", javaType = String.class)
    })
    List<TaggingRecordRow> listTaggingRecordsByIds(@Param("ids") List<Long> ids);

    /** 复制打标结果用：首条有效记录的标签与映射。 */
    @Select("SELECT id, tag_name, tag_type, tag_source, evidence_text, ai_signal"
            + " FROM job_tag WHERE job_id = #{jobId} ORDER BY id")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "tag_name", javaType = String.class),
            @Arg(column = "tag_type", javaType = String.class),
            @Arg(column = "tag_source", javaType = String.class),
            @Arg(column = "evidence_text", javaType = String.class),
            @Arg(column = "ai_signal", javaType = Integer.class)
    })
    List<JobTagCopyRow> listJobTagsForCopy(@Param("jobId") long jobId);

    @Select("SELECT std_tag_id, map_status, map_method FROM tag_mapping"
            + " WHERE job_tag_id = #{jobTagId}")
    @ConstructorArgs({
            @Arg(column = "std_tag_id", javaType = Long.class),
            @Arg(column = "map_status", javaType = String.class),
            @Arg(column = "map_method", javaType = String.class)
    })
    List<TagMappingCopyRow> listTagMappingsForCopy(@Param("jobTagId") long jobTagId);

    /** 复制首条有效记录的岗位族/AI 协同/标注状态，重复记录不再单独调用模型。 */
    @Update("UPDATE job_record t JOIN job_record s ON s.id = #{sourceId}"
            + " SET t.job_family = COALESCE(t.job_family, s.job_family),"
            + " t.ai_collab_flag = s.ai_collab_flag,"
            + " t.ai_collab_type = s.ai_collab_type,"
            + " t.labeling_status = 'COMPLETED'"
            + " WHERE t.id = #{targetId}")
    int copyTaggingFields(@Param("sourceId") long sourceId, @Param("targetId") long targetId);

    record JobRow(Long id, Long taskId, String jobFamily, String labelingStatus,
                  Boolean duplicateFlag) {
    }

    record JobTagCopyRow(Long id, String tagName, String tagType, String tagSource,
                         String evidenceText, Integer aiSignal) {
    }

    record TagMappingCopyRow(Long stdTagId, String mapStatus, String mapMethod) {
    }

    record TaggingRecordRow(Long id, Long companyId, String companyName, String jobName,
                            String jobDescription) {
    }

    record StdTagRow(Long id, String tagName, String tagType) {
    }
}
