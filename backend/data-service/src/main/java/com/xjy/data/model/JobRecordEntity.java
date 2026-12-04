package com.xjy.data.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 岗位记录入库实体（TABLE-16 job_record，标准字段映射后写入正式表）。
 * Implements: db-design.md#TABLE-16；spec.md#REQ-05、INV-01/INV-08。
 */
public class JobRecordEntity {

    private Long id;
    private Long taskId;
    private Long companyId;
    private String companyName;
    private String jobName;
    private String workCity;
    private String province;
    private String district;
    private String workAddress;
    private String industryCategory;
    private LocalDate publishDate;
    private String salaryRaw;
    private String jobText;
    private String educationRequirement;
    private String workExperience;
    private String ageRequirement;
    private String languageRequirement;
    private String jobType;
    private String majorRequirement;
    private String genderRequirement;
    private String recruitmentReq;
    private boolean duplicateFlag;
    private Long duplicateOfId;
    private String benefits;
    private String contactName;
    private String contactPhone;
    private String jobStatus;
    private String jobTags;
    private String skillRequirement;
    private String department;
    private String subordinateCount;
    private String relatedCompanyName;
    private String hrAgencyInfo;
    private String hrAgencyCert;
    private String agencyRelationCert;
    private String sourceChannel;
    private LocalDateTime collectedAt;
    private String sourceUrl;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTaskId() {
        return taskId;
    }

    public void setTaskId(Long taskId) {
        this.taskId = taskId;
    }

    public Long getCompanyId() {
        return companyId;
    }

    public void setCompanyId(Long companyId) {
        this.companyId = companyId;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getJobName() {
        return jobName;
    }

    public void setJobName(String jobName) {
        this.jobName = jobName;
    }

    public String getWorkCity() {
        return workCity;
    }

    public void setWorkCity(String workCity) {
        this.workCity = workCity;
    }

    public String getProvince() {
        return province;
    }

    public void setProvince(String province) {
        this.province = province;
    }

    public String getDistrict() {
        return district;
    }

    public void setDistrict(String district) {
        this.district = district;
    }

    public String getWorkAddress() {
        return workAddress;
    }

    public void setWorkAddress(String workAddress) {
        this.workAddress = workAddress;
    }

    public String getIndustryCategory() {
        return industryCategory;
    }

    public void setIndustryCategory(String industryCategory) {
        this.industryCategory = industryCategory;
    }

    public LocalDate getPublishDate() {
        return publishDate;
    }

    public void setPublishDate(LocalDate publishDate) {
        this.publishDate = publishDate;
    }

    public String getSalaryRaw() {
        return salaryRaw;
    }

    public void setSalaryRaw(String salaryRaw) {
        this.salaryRaw = salaryRaw;
    }

    public String getJobText() {
        return jobText;
    }

    public void setJobText(String jobText) {
        this.jobText = jobText;
    }

    public String getEducationRequirement() {
        return educationRequirement;
    }

    public void setEducationRequirement(String educationRequirement) {
        this.educationRequirement = educationRequirement;
    }

    public String getWorkExperience() {
        return workExperience;
    }

    public void setWorkExperience(String workExperience) {
        this.workExperience = workExperience;
    }

    public String getAgeRequirement() {
        return ageRequirement;
    }

    public void setAgeRequirement(String ageRequirement) {
        this.ageRequirement = ageRequirement;
    }

    public String getLanguageRequirement() {
        return languageRequirement;
    }

    public void setLanguageRequirement(String languageRequirement) {
        this.languageRequirement = languageRequirement;
    }

    public String getJobType() {
        return jobType;
    }

    public void setJobType(String jobType) {
        this.jobType = jobType;
    }

    public String getMajorRequirement() {
        return majorRequirement;
    }

    public void setMajorRequirement(String majorRequirement) {
        this.majorRequirement = majorRequirement;
    }

    public String getGenderRequirement() {
        return genderRequirement;
    }

    public void setGenderRequirement(String genderRequirement) {
        this.genderRequirement = genderRequirement;
    }

    public String getRecruitmentReq() {
        return recruitmentReq;
    }

    public void setRecruitmentReq(String recruitmentReq) {
        this.recruitmentReq = recruitmentReq;
    }

    public boolean isDuplicateFlag() {
        return duplicateFlag;
    }

    public void setDuplicateFlag(boolean duplicateFlag) {
        this.duplicateFlag = duplicateFlag;
    }

    public Long getDuplicateOfId() {
        return duplicateOfId;
    }

    public void setDuplicateOfId(Long duplicateOfId) {
        this.duplicateOfId = duplicateOfId;
    }

    public String getBenefits() {
        return benefits;
    }

    public void setBenefits(String benefits) {
        this.benefits = benefits;
    }

    public String getContactName() {
        return contactName;
    }

    public void setContactName(String contactName) {
        this.contactName = contactName;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }

    public String getJobStatus() {
        return jobStatus;
    }

    public void setJobStatus(String jobStatus) {
        this.jobStatus = jobStatus;
    }

    public String getJobTags() {
        return jobTags;
    }

    public void setJobTags(String jobTags) {
        this.jobTags = jobTags;
    }

    public String getSkillRequirement() {
        return skillRequirement;
    }

    public void setSkillRequirement(String skillRequirement) {
        this.skillRequirement = skillRequirement;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public String getSubordinateCount() {
        return subordinateCount;
    }

    public void setSubordinateCount(String subordinateCount) {
        this.subordinateCount = subordinateCount;
    }

    public String getRelatedCompanyName() {
        return relatedCompanyName;
    }

    public void setRelatedCompanyName(String relatedCompanyName) {
        this.relatedCompanyName = relatedCompanyName;
    }

    public String getHrAgencyInfo() {
        return hrAgencyInfo;
    }

    public void setHrAgencyInfo(String hrAgencyInfo) {
        this.hrAgencyInfo = hrAgencyInfo;
    }

    public String getHrAgencyCert() {
        return hrAgencyCert;
    }

    public void setHrAgencyCert(String hrAgencyCert) {
        this.hrAgencyCert = hrAgencyCert;
    }

    public String getAgencyRelationCert() {
        return agencyRelationCert;
    }

    public void setAgencyRelationCert(String agencyRelationCert) {
        this.agencyRelationCert = agencyRelationCert;
    }

    public String getSourceChannel() {
        return sourceChannel;
    }

    public void setSourceChannel(String sourceChannel) {
        this.sourceChannel = sourceChannel;
    }

    public LocalDateTime getCollectedAt() {
        return collectedAt;
    }

    public void setCollectedAt(LocalDateTime collectedAt) {
        this.collectedAt = collectedAt;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }
}
