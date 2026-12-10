package com.xjy.data.mapper;

import com.xjy.data.model.AchievementRow;
import com.xjy.data.model.CategoryAggregate;
import com.xjy.data.model.KeyConclusion;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 建设成果台账数据访问（data_db achievement_ledger）。
 * Implements: spec.md#REQ-59、REQ-60、REQ-62；plan.md#3.2 年度/近三年统计口径。
 */
@Mapper
public interface AchievementLedgerMapper {

    /** 指定年度按类别汇总（item_kind=ACHIEVEMENT）：本年完成、累计与完成进度均值。 */
    @Select("SELECT `year` AS `year`, category, SUM(yearly_completed) AS yearlyCompleted,"
            + " SUM(cumulative) AS cumulative, AVG(progress_pct) AS avgProgress"
            + " FROM achievement_ledger WHERE item_kind = 'ACHIEVEMENT' AND `year` = #{year}"
            + " GROUP BY `year`, category")
    List<CategoryAggregate> aggregate(@Param("year") int year);

    /** 近三年区间按年度、类别汇总（含起止年）。 */
    @Select("SELECT `year` AS `year`, category, SUM(yearly_completed) AS yearlyCompleted,"
            + " SUM(cumulative) AS cumulative, AVG(progress_pct) AS avgProgress"
            + " FROM achievement_ledger WHERE item_kind = 'ACHIEVEMENT'"
            + " AND `year` BETWEEN #{startYear} AND #{endYear}"
            + " GROUP BY `year`, category")
    List<CategoryAggregate> aggregateRange(@Param("startYear") int startYear,
                                           @Param("endYear") int endYear);

    /** 指定年度关键结论（item_kind=CONCLUSION），按录入顺序。 */
    @Select("SELECT conclusion_text AS conclusion, support_metric AS supportMetric,"
            + " jump_ref AS jumpRef FROM achievement_ledger"
            + " WHERE item_kind = 'CONCLUSION' AND `year` = #{year} ORDER BY id")
    List<KeyConclusion> listConclusions(@Param("year") int year);

    /** 指定年度成果台账（item_kind=ACHIEVEMENT），按五类成果固定顺序、同类别录入顺序。 */
    @Select("SELECT category, achievement_name AS achievementName,"
            + " yearly_completed AS yearlyCompleted, cumulative,"
            + " responsible_org AS responsibleOrg, progress_pct AS progressPct,"
            + " ach_status AS achStatus FROM achievement_ledger"
            + " WHERE item_kind = 'ACHIEVEMENT' AND `year` = #{year}"
            + " ORDER BY FIELD(category, 'PROFESSION', 'COURSE_CONTENT', 'SKILL_POINT',"
            + " 'PRACTICE_PROJECT', 'TEACHING_RESOURCE'), id")
    List<AchievementRow> listAchievements(@Param("year") int year);

    /** 删除指定年度已生成的关键结论（重新生成前替换）。 */
    @Delete("DELETE FROM achievement_ledger WHERE item_kind = 'CONCLUSION' AND `year` = #{year}")
    int deleteConclusions(@Param("year") int year);

    /** 写入一条年度关键结论。 */
    @Insert("INSERT INTO achievement_ledger"
            + " (item_kind, `year`, conclusion_text, support_metric, jump_ref)"
            + " VALUES ('CONCLUSION', #{year}, #{conclusion}, #{supportMetric}, #{jumpRef})")
    int insertConclusion(@Param("year") int year, @Param("conclusion") String conclusion,
                         @Param("supportMetric") String supportMetric,
                         @Param("jumpRef") String jumpRef);
}
