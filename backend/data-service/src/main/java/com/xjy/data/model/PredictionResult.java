package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 人才需求预测结果实体（TABLE-46 prediction_result，data_db）：只存结果与元数据，历史序列回查 job_record。
 * Implements: db-design.md#TABLE-46、H-18；spec.md#REQ-72、AC-98。
 */
public class PredictionResult {

    private Long id;
    private String modelType;
    private String modelVersion;
    private String periodType;
    private String targetPeriod;
    private String region;
    private String industry;
    private String jobFamily;
    private double predictedValue;
    private String trendDirection;
    private String growthHint;
    private double mape;
    private int samplePeriods;
    private LocalDateTime generatedAt;

    public PredictionResult() {
    }

    public PredictionResult(String modelType, String modelVersion, String periodType,
                            String targetPeriod, String region, String industry, String jobFamily,
                            double predictedValue, String trendDirection, String growthHint,
                            double mape, int samplePeriods, LocalDateTime generatedAt) {
        this.modelType = modelType;
        this.modelVersion = modelVersion;
        this.periodType = periodType;
        this.targetPeriod = targetPeriod;
        this.region = region;
        this.industry = industry;
        this.jobFamily = jobFamily;
        this.predictedValue = predictedValue;
        this.trendDirection = trendDirection;
        this.growthHint = growthHint;
        this.mape = mape;
        this.samplePeriods = samplePeriods;
        this.generatedAt = generatedAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getModelType() {
        return modelType;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public String getPeriodType() {
        return periodType;
    }

    public String getTargetPeriod() {
        return targetPeriod;
    }

    public String getRegion() {
        return region;
    }

    public String getIndustry() {
        return industry;
    }

    public String getJobFamily() {
        return jobFamily;
    }

    public double getPredictedValue() {
        return predictedValue;
    }

    public String getTrendDirection() {
        return trendDirection;
    }

    public String getGrowthHint() {
        return growthHint;
    }

    public double getMape() {
        return mape;
    }

    public int getSamplePeriods() {
        return samplePeriods;
    }

    public LocalDateTime getGeneratedAt() {
        return generatedAt;
    }
}
