package com.xjy.data.model;

/**
 * 导入临时记录持久化实体（TABLE-13 import_temp_record，脱敏后的标准字段 JSON）。
 * Implements: db-design.md#TABLE-13；spec.md#INV-08（校验不通过仅留临时表并标记废弃）。
 */
public class ImportTempRecordEntity {

    private Long taskId;
    private Integer rowNo;
    private String rawPayloadJson;
    private String validationStatus;
    private boolean discardFlag;
    private String errorDetail;

    public ImportTempRecordEntity(Integer rowNo, String rawPayloadJson, String validationStatus,
                                  boolean discardFlag, String errorDetail) {
        this.rowNo = rowNo;
        this.rawPayloadJson = rawPayloadJson;
        this.validationStatus = validationStatus;
        this.discardFlag = discardFlag;
        this.errorDetail = errorDetail;
    }

    public Long getTaskId() {
        return taskId;
    }

    public void setTaskId(Long taskId) {
        this.taskId = taskId;
    }

    public Integer getRowNo() {
        return rowNo;
    }

    public String getRawPayloadJson() {
        return rawPayloadJson;
    }

    public String getValidationStatus() {
        return validationStatus;
    }

    public boolean isDiscardFlag() {
        return discardFlag;
    }

    public String getErrorDetail() {
        return errorDetail;
    }
}
