package com.xjy.data.client;

import com.xjy.data.model.CourseImpactFactsVO;
import com.xjy.data.model.CourseSkillPointSnapshotVO;
import com.xjy.data.model.CourseUpdatePromptVO;
import com.xjy.data.model.SkillSnapshotVO;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * curriculum-service 内部接口客户端（OpenFeign，不经网关）：课程侧技能标签快照、技能点快照与更新提示只读快照。
 * 超时/不可用由调用方显式失败（UH-17），禁止空集合参与统计。
 * Implements: plan.md#3.2 `/internal/course/skill-snapshot`、`/internal/course/skill-points`、
 * `/internal/course/update-prompts`；spec.md#REQ-15、AC-19、REQ-42、AC-43、REQ-06。
 */
@FeignClient(name = "curriculum-service")
public interface CourseClient {

    @GetMapping("/internal/course/skill-snapshot")
    SkillSnapshotVO skillSnapshot();

    @GetMapping("/internal/course/skill-points")
    List<CourseSkillPointSnapshotVO> skillPoints();

    @GetMapping("/internal/course/impact-facts")
    CourseImpactFactsVO impactFacts();

    @GetMapping("/internal/course/update-prompts")
    List<CourseUpdatePromptVO> updatePrompts();
}
