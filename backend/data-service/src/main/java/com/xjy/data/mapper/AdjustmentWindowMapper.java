package com.xjy.data.mapper;

import com.xjy.data.model.AdjustmentWindowEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 调整窗口数据访问：读取最近窗口、回写评审进度、统计待确认建议数。
 * Implements: spec.md#REQ-49；db-design.md TABLE-25。
 */
@Mapper
public interface AdjustmentWindowMapper {

    /** 取最近配置的调整窗口（窗口配置为系统管理员/数据分析员维护）。 */
    @Select("SELECT id, window_name, start_date, end_date, current_stage, review_stages_json"
            + " FROM adjustment_window ORDER BY id DESC LIMIT 1")
    AdjustmentWindowEntity findLatest();

    /** 回写评审阶段 JSON 与当前阶段（审批动作持久化）。 */
    @Update("UPDATE adjustment_window SET current_stage = #{currentStage},"
            + " review_stages_json = #{reviewStagesJson} WHERE id = #{id}")
    int updateProgress(@Param("id") long id, @Param("currentStage") String currentStage,
                       @Param("reviewStagesJson") String reviewStagesJson);

    /** 新建一个评审窗口（新主题），最新窗口在页面展示。 */
    @Insert("INSERT INTO adjustment_window"
            + " (window_name, start_date, end_date, current_stage, review_stages_json)"
            + " VALUES (#{windowName}, #{startDate}, #{endDate}, #{currentStage},"
            + " #{reviewStagesJson})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AdjustmentWindowEntity entity);

    /** 当前评审阶段的待确认数=建议清单中待确认条数。 */
    @Select("SELECT COUNT(*) FROM adjustment_suggestion WHERE status = 'PENDING'")
    long countPendingSuggestions();
}
