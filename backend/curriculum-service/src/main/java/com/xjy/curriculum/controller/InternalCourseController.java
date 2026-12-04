package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.CourseImpactFactsVO;
import com.xjy.curriculum.model.CourseSkillPointSnapshotVO;
import com.xjy.curriculum.model.SkillSnapshotVO;
import com.xjy.curriculum.model.UpdatePromptVO;
import com.xjy.curriculum.service.CourseImpactService;
import com.xjy.curriculum.service.CourseSkillSnapshotService;
import com.xjy.curriculum.service.UpdatePromptService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部接口（OpenFeign，不经网关）：课程侧技能标签快照、技能点快照、调整影响评估事实与更新提示只读快照。
 * 返回原始 VO（非 Result 包装），与 data-service 契约一致。
 * Implements: plan.md#3.2 `/internal/course/skill-snapshot`、`/internal/course/skill-points`、
 * `/internal/course/impact-facts`、`/internal/course/update-prompts`（v3.47.0）。
 */
@RestController
@RequestMapping("/internal/course")
public class InternalCourseController {

    private final CourseSkillSnapshotService courseSkillSnapshotService;
    private final CourseImpactService courseImpactService;
    private final UpdatePromptService updatePromptService;

    public InternalCourseController(CourseSkillSnapshotService courseSkillSnapshotService,
                                    CourseImpactService courseImpactService,
                                    UpdatePromptService updatePromptService) {
        this.courseSkillSnapshotService = courseSkillSnapshotService;
        this.courseImpactService = courseImpactService;
        this.updatePromptService = updatePromptService;
    }

    @GetMapping("/skill-snapshot")
    public SkillSnapshotVO skillSnapshot() {
        return courseSkillSnapshotService.skillSnapshot();
    }

    /** 课程技能点快照：课程/模块/技能点名称与关联技能标签，供导入自动分析匹配岗位技能覆盖。 */
    @GetMapping("/skill-points")
    public List<CourseSkillPointSnapshotVO> skillPoints() {
        return courseSkillSnapshotService.skillPoints();
    }

    @GetMapping("/impact-facts")
    public CourseImpactFactsVO impactFacts() {
        return courseImpactService.impactFacts();
    }

    /** 课程更新提示只读快照：读取 update_hint 持久化结果，不触发重建。 */
    @GetMapping("/update-prompts")
    public List<UpdatePromptVO> updatePrompts() {
        return updatePromptService.storedPrompts();
    }
}
