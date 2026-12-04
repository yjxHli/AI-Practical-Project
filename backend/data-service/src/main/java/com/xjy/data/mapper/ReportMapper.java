package com.xjy.data.mapper;

import com.xjy.data.model.ReportEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 报告数据访问（data_db）。
 * Implements: spec.md#REQ-26、REQ-58、REQ-61；db-design.md TABLE-27。
 */
@Mapper
public interface ReportMapper {

    String COLUMNS = "id, report_code, report_name, `format`, file_size, report_status,"
            + " version_tag, summary, cover_period, page_count, object_key,"
            + " review_progress_json, review_opinions_json, created_at";

    @Select("SELECT " + COLUMNS + " FROM report WHERE id = #{id}")
    ReportEntity findById(@Param("id") long id);

    /** 报告库列表（加载全部，id 倒序；status 为空不过滤）。 */
    @Select("<script>SELECT " + COLUMNS + " FROM report WHERE 1 = 1"
            + "<if test='status != null'> AND report_status = #{status}</if>"
            + " ORDER BY id DESC</script>")
    List<ReportEntity> list(@Param("status") String status);

    /** 当日报告编号基数（RPT-yyyyMMdd- 前缀），用于生成当日序号。 */
    @Select("SELECT COUNT(*) FROM report WHERE report_code LIKE CONCAT(#{prefix}, '%')")
    long countByCodePrefix(@Param("prefix") String prefix);

    @Insert("INSERT INTO report (report_code, report_name, `format`, file_size, report_status,"
            + " version_tag, summary, cover_period, page_count, object_key,"
            + " review_progress_json, review_opinions_json, created_at)"
            + " VALUES (#{reportCode}, #{reportName}, #{format}, #{fileSize}, #{reportStatus},"
            + " #{versionTag}, #{summary}, #{coverPeriod}, #{pageCount}, #{objectKey},"
            + " #{reviewProgressJson}, #{reviewOpinionsJson}, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ReportEntity report);

    @Update("UPDATE report SET report_status = #{status} WHERE id = #{id}")
    int updateStatus(@Param("id") long id, @Param("status") String status);

    @Update("UPDATE report SET review_progress_json = #{progressJson},"
            + " review_opinions_json = #{opinionsJson} WHERE id = #{id}")
    int updateReviewData(@Param("id") long id, @Param("progressJson") String progressJson,
                         @Param("opinionsJson") String opinionsJson);
}
