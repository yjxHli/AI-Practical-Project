package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 【软数智云】目标企业清单记录（TABLE-45 target_company）。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2 TargetCompanyVO。
 */
public class TargetCompanyVO {

    private String companyName;
    private String sourceFile;
    private LocalDateTime importedAt;
    private String importedBy;

    public TargetCompanyVO() {
    }

    public TargetCompanyVO(String companyName, String sourceFile, LocalDateTime importedAt,
                           String importedBy) {
        this.companyName = companyName;
        this.sourceFile = sourceFile;
        this.importedAt = importedAt;
        this.importedBy = importedBy;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getSourceFile() {
        return sourceFile;
    }

    public void setSourceFile(String sourceFile) {
        this.sourceFile = sourceFile;
    }

    public LocalDateTime getImportedAt() {
        return importedAt;
    }

    public void setImportedAt(LocalDateTime importedAt) {
        this.importedAt = importedAt;
    }

    public String getImportedBy() {
        return importedBy;
    }

    public void setImportedBy(String importedBy) {
        this.importedBy = importedBy;
    }
}
