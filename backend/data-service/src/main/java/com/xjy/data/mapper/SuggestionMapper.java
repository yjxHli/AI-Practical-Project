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
