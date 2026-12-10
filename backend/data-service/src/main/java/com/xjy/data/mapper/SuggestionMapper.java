package com.xjy.data.mapper;

import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionTypeCount;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 专业调整建议数据访问（data_db 单库；无课程库写路径，INV-05）。
 * Implements: spec.md#REQ-21、AC-26、INV-05；db-design.md TABLE-24。
 */
@Mapper
public interface SuggestionMapper {

    @Select("SELECT id, suggestion_code, suggestion_type, priority, description,"
            + " data_tags_json, evidence_source, confidence_pct, status,"
            + " target_course_system_key, responsible_org, target_grade, impact_scope,"
            + " source_type, version FROM adjustment_suggestion WHERE id = #{id}")
    SuggestionEntity findById(@Param("id") long id);

    /** 采纳：仅迁移状态并递增版本（乐观锁，PENDING 才可采纳）。 */
    @Update("UPDATE adjustment_suggestion SET status = 'CONFIRMED', version = version + 1"
            + " WHERE id = #{id} AND version = #{version} AND status = 'PENDING'")
    int adopt(@Param("id") long id, @Param("version") int version);

    /** 建议清单（加载全部，按 id 倒序；type/status 为空不过滤）。 */
    @Select("<script>"
            + "SELECT id, suggestion_code, suggestion_type, priority, description,"
            + " data_tags_json, evidence_source, confidence_pct, status,"
            + " target_course_system_key, responsible_org, target_grade, impact_scope,"
            + " source_type, version FROM adjustment_suggestion WHERE 1 = 1"
            + "<if test='type != null'> AND suggestion_type = #{type}</if>"
            + "<if test='status != null'> AND status = #{status}</if>"
            + " ORDER BY id DESC"
            + "</script>")
    List<SuggestionEntity> list(@Param("type") String type, @Param("status") String status);

    /** 指定报告关联的建议清单（报告编制时手动多选写入 report_suggestion）。 */
    @Select("<script>"
            + "SELECT s.id, s.suggestion_code, s.suggestion_type, s.priority, s.description,"
            + " s.data_tags_json, s.evidence_source, s.confidence_pct, s.status,"
            + " s.target_course_system_key, s.responsible_org, s.target_grade, s.impact_scope,"
            + " s.source_type, s.version FROM adjustment_suggestion s WHERE 1 = 1"
            + "<if test='type != null'> AND s.suggestion_type = #{type}</if>"
            + "<if test='status != null'> AND s.status = #{status}</if>"
            + " AND EXISTS (SELECT 1 FROM report_suggestion rs"
            + " WHERE rs.suggestion_id = s.id AND rs.report_id = #{reportId})"
            + " ORDER BY s.id DESC"
            + "</script>")
    List<SuggestionEntity> listByReport(@Param("reportId") long reportId,
                                        @Param("type") String type,
                                        @Param("status") String status);

    /** 建议总数（年度统计卡分母）。 */
    @Select("SELECT COUNT(*) FROM adjustment_suggestion")
    long countAll();

    /** 指定状态建议数（年度统计卡执行率分子）。 */
    @Select("SELECT COUNT(*) FROM adjustment_suggestion WHERE status = #{status}")
    long countByStatus(@Param("status") String status);

    /** 类型分布（统计卡，全量口径）。 */
    @Select("SELECT suggestion_type AS suggestionType, COUNT(*) AS total"
            + " FROM adjustment_suggestion GROUP BY suggestion_type")
    List<SuggestionTypeCount> countByType();

    /** 当日建议编号基数（ADJ-yyyyMMdd- 前缀），用于生成当日序号。 */
    @Select("SELECT COUNT(*) FROM adjustment_suggestion WHERE suggestion_code LIKE CONCAT(#{prefix}, '%')")
    long countByCodePrefix(@Param("prefix") String prefix);

    /** 当日编号最大序号（避免删除/回滚造成空洞后 count+1 撞唯一键）。 */
    @Select("SELECT COALESCE(MAX(CAST(SUBSTRING(suggestion_code, LENGTH(#{prefix}) + 1) AS UNSIGNED)), 0)"
            + " FROM adjustment_suggestion WHERE suggestion_code LIKE CONCAT(#{prefix}, '%')")
    long maxCodeSuffix(@Param("prefix") String prefix);

    /** 按建议编号查找既有记录（同日重跑/重试幂等）。 */
    @Select("SELECT id, suggestion_code, suggestion_type, priority, description,"
            + " data_tags_json, evidence_source, confidence_pct, status,"
            + " target_course_system_key, responsible_org, target_grade, impact_scope,"
            + " source_type, version FROM adjustment_suggestion WHERE suggestion_code = #{code}")
    SuggestionEntity findByCode(@Param("code") String code);

    /**
     * 幂等更新内容：仅更新建议内容字段，保留人工维护的 status/version/source_type，
     * 避免重试把已确认建议回退为待确认（INV-05）。
     */
    @Update("UPDATE adjustment_suggestion SET suggestion_type = #{suggestionType},"
            + " priority = #{priority}, description = #{description}, data_tags_json = #{dataTagsJson},"
            + " evidence_source = #{evidenceSource}, confidence_pct = #{confidencePct}"
            + " WHERE id = #{id}")
    int updateContent(SuggestionEntity suggestion);

    /** 新增建议（关联洞察转建议，source_type=INSIGHT）。 */
    @Insert("INSERT INTO adjustment_suggestion (suggestion_code, suggestion_type, priority,"
            + " description, data_tags_json, evidence_source, confidence_pct, status,"
            + " target_course_system_key, responsible_org, target_grade, impact_scope,"
            + " source_type, version) VALUES (#{suggestionCode}, #{suggestionType}, #{priority},"
            + " #{description}, #{dataTagsJson}, #{evidenceSource}, #{confidencePct}, #{status},"
            + " #{targetCourseSystemKey}, #{responsibleOrg}, #{targetGrade}, #{impactScope},"
            + " #{sourceType}, #{version})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(SuggestionEntity suggestion);
}
