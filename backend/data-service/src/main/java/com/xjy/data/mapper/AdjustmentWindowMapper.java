package com.xjy.data.mapper;

import com.xjy.data.model.AdjustmentWindowEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 调整窗口数据访问（展示性，只读）。
 * Implements: spec.md#REQ-49；db-design.md TABLE-25。
 */
@Mapper
public interface AdjustmentWindowMapper {

    /** 取最近配置的调整窗口（窗口配置为系统管理员/数据分析员维护）。 */
    @Select("SELECT id, window_name, start_date, end_date, current_stage, review_stages_json"
            + " FROM adjustment_window ORDER BY id DESC LIMIT 1")
    AdjustmentWindowEntity findLatest();
}
