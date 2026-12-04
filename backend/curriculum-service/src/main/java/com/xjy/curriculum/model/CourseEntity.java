package com.xjy.curriculum.model;

import java.math.BigDecimal;

/**
 * 课程持久化实体（TABLE-33 course）。
 * Implements: db-design.md#TABLE-33；spec.md#REQ-17。
 */
public class CourseEntity {

    private Long id;
    private Long courseSystemId;
    private String courseName;
    private String courseCode;
    private String catalog;
    private String semester;
    private BigDecimal credits;
    private Integer hours;
    private String owner;
    private String positioningGoal;
    private String syllabusJson;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCourseSystemId() {
        return courseSystemId;
    }

    public void setCourseSystemId(Long courseSystemId) {
        this.courseSystemId = courseSystemId;
    }

    public String getCourseName() {
        return courseName;
    }

    public void setCourseName(String courseName) {
        this.courseName = courseName;
    }

    public String getCourseCode() {
        return courseCode;
    }

    public void setCourseCode(String courseCode) {
        this.courseCode = courseCode;
    }

    public String getCatalog() {
        return catalog;
    }

    public void setCatalog(String catalog) {
        this.catalog = catalog;
    }

    public String getSemester() {
        return semester;
    }

    public void setSemester(String semester) {
        this.semester = semester;
    }

    public BigDecimal getCredits() {
        return credits;
    }

    public void setCredits(BigDecimal credits) {
        this.credits = credits;
    }

    public Integer getHours() {
        return hours;
    }

    public void setHours(Integer hours) {
        this.hours = hours;
    }

    public String getOwner() {
        return owner;
    }

    public void setOwner(String owner) {
        this.owner = owner;
    }

    public String getPositioningGoal() {
        return positioningGoal;
    }

    public void setPositioningGoal(String positioningGoal) {
        this.positioningGoal = positioningGoal;
    }

    public String getSyllabusJson() {
        return syllabusJson;
    }

    public void setSyllabusJson(String syllabusJson) {
        this.syllabusJson = syllabusJson;
    }
}
