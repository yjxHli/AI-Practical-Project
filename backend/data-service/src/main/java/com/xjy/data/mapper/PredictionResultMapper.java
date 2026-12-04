package com.xjy.data.mapper;

import com.xjy.data.model.PredictionResult;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;

/**
 * 需求预测结果持久化（TABLE-46 prediction_result）。
 * Implements: db-design.md#TABLE-46、H-18；spec.md#REQ-72、AC-98。
 */
@Mapper
public interface PredictionResultMapper {

    @Insert("INSERT INTO prediction_result (model_type, model_version, period_type, target_period,"
            + " region, industry, job_family, predicted_value, trend_direction, growth_hint,"
            + " mape, sample_periods, generated_at)"
            + " VALUES (#{modelType}, #{modelVersion}, #{periodType}, #{targetPeriod},"
            + " #{region}, #{industry}, #{jobFamily}, #{predictedValue}, #{trendDirection},"
            + " #{growthHint}, #{mape}, #{samplePeriods}, #{generatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(PredictionResult result);
}
