package com.xjy.curriculum.model;

/**
 * 知识技能点持久化实体（TABLE-34 skill_point）。
 * Implements: db-design.md#TABLE-34；spec.md#REQ-18。
 */
public class SkillPointEntity {

    private Long id;
    private Long courseId;
    private String skillPointCode;
    private String moduleName;
    private String pointName;
    private String abilityGoal;
    private String bloomLevel;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCourseId() {
        return courseId;
    }

    public void setCourseId(Long courseId) {
        this.courseId = courseId;
    }

    public String getSkillPointCode() {
        return skillPointCode;
    }

    public void setSkillPointCode(String skillPointCode) {
        this.skillPointCode = skillPointCode;
    }

    public String getModuleName() {
        return moduleName;
    }

    public void setModuleName(String moduleName) {
        this.moduleName = moduleName;
    }

    public String getPointName() {
        return pointName;
    }

    public void setPointName(String pointName) {
        this.pointName = pointName;
    }

    public String getAbilityGoal() {
        return abilityGoal;
    }

    public void setAbilityGoal(String abilityGoal) {
        this.abilityGoal = abilityGoal;
    }

    public String getBloomLevel() {
        return bloomLevel;
    }

    public void setBloomLevel(String bloomLevel) {
        this.bloomLevel = bloomLevel;
    }
}
