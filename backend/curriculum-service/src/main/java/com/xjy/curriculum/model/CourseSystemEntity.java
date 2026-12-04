package com.xjy.curriculum.model;

/**
 * 课程体系持久化实体（TABLE-32 course_system）。
 * Implements: db-design.md#TABLE-32；spec.md#REQ-16。
 */
public class CourseSystemEntity {

    private Long id;
    private String majorName;
    private String academicYear;
    private String versionNo;
    private String remark;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getMajorName() {
        return majorName;
    }

    public void setMajorName(String majorName) {
        this.majorName = majorName;
    }

    public String getAcademicYear() {
        return academicYear;
    }

    public void setAcademicYear(String academicYear) {
        this.academicYear = academicYear;
    }

    public String getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(String versionNo) {
        this.versionNo = versionNo;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
