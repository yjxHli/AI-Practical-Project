package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseSkillSnapshotMapper;
import com.xjy.curriculum.model.CourseSkillPointSnapshotVO;
import com.xjy.curriculum.model.CourseSkillPointTagRow;
import com.xjy.curriculum.model.SkillSnapshotVO;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 课程技能快照服务：输出课程技能点覆盖的标准技能标签 id 集合，
 * 以及技能点（课程/模块/名称/关联标签）快照，供导入自动分析判断岗位技能覆盖情况。
 * Implements: plan.md#3.2 `/internal/course/skill-snapshot`、`/internal/course/skill-points`；
 * spec.md#REQ-15、AC-19、REQ-06、REQ-18。
 */
@Service
public class CourseSkillSnapshotService {

    private final CourseSkillSnapshotMapper courseSkillSnapshotMapper;

    public CourseSkillSnapshotService(CourseSkillSnapshotMapper courseSkillSnapshotMapper) {
        this.courseSkillSnapshotMapper = courseSkillSnapshotMapper;
    }

    public SkillSnapshotVO skillSnapshot() {
        return new SkillSnapshotVO(courseSkillSnapshotMapper.listCourseStandardTagIds());
    }

    /** 技能点快照：按技能点聚合多行标签，保持课程/模块顺序。 */
    public List<CourseSkillPointSnapshotVO> skillPoints() {
        Map<Long, CourseSkillPointTagRow> points = new LinkedHashMap<>();
        Map<Long, List<String>> tags = new LinkedHashMap<>();
        for (CourseSkillPointTagRow row : courseSkillSnapshotMapper.listCourseSkillPoints()) {
            if (row == null || row.skillPointId() == null) {
                continue;
            }
            points.putIfAbsent(row.skillPointId(), row);
            List<String> pointTags = tags.computeIfAbsent(row.skillPointId(),
                    key -> new ArrayList<>());
            if (row.tagName() != null && !row.tagName().isBlank()) {
                pointTags.add(row.tagName().trim());
            }
        }
        return points.values().stream()
                .map(row -> new CourseSkillPointSnapshotVO(row.skillPointId(), row.courseId(),
                        row.courseName(), row.moduleName(), row.pointName(),
                        List.copyOf(tags.getOrDefault(row.skillPointId(), List.of()))))
                .toList();
    }
}
