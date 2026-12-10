package com.xjy.data.model;

/**
 * 导入任务持久化实体（TABLE-12 import_task，插入时回填自增 id）。
 * Implements: db-design.md#TABLE-12；spec.md#REQ-06（五态状态机）。
 */
public class ImportTaskEntity {

    private Long id;
    private String taskCode;
    private String fileName;
    private String fileObjectKey;
    private Long fileSizeBytes;
    private String sourceChannel;
    private Integer totalRecords;
    private String status;
    private String batchStatus;
    private String batchMessage;
    private Long collectTaskId;
    private String collectStatus;
    private Long fetchedBytes;
    private String errorMessage;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTaskCode() {
        return taskCode;
    }

    public void setTaskCode(String taskCode) {
        this.taskCode = taskCode;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getFileObjectKey() {
        return fileObjectKey;
    }

    public void setFileObjectKey(String fileObjectKey) {
        this.fileObjectKey = fileObjectKey;
    }

    public Long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(Long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public String getSourceChannel() {
        return sourceChannel;
    }

    public void setSourceChannel(String sourceChannel) {
        this.sourceChannel = sourceChannel;
    }

    public Integer getTotalRecords() {
        return totalRecords;
    }

    public void setTotalRecords(Integer totalRecords) {
        this.totalRecords = totalRecords;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getBatchStatus() {
        return batchStatus;
    }

    public void setBatchStatus(String batchStatus) {
        this.batchStatus = batchStatus;
    }

    public String getBatchMessage() {
        return batchMessage;
    }

    public void setBatchMessage(String batchMessage) {
        this.batchMessage = batchMessage;
    }

    public Long getCollectTaskId() {
        return collectTaskId;
    }

    public void setCollectTaskId(Long collectTaskId) {
        this.collectTaskId = collectTaskId;
    }

    public String getCollectStatus() {
        return collectStatus;
    }

    public void setCollectStatus(String collectStatus) {
        this.collectStatus = collectStatus;
    }

    public Long getFetchedBytes() {
        return fetchedBytes;
    }

    public void setFetchedBytes(Long fetchedBytes) {
        this.fetchedBytes = fetchedBytes;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
}
