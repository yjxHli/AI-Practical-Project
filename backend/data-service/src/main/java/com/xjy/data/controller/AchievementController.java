package com.xjy.data.controller;

import com.xjy.data.model.AchievementVO;
import com.xjy.data.service.AchievementService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 年度建设成果台账。
 * Implements: spec.md#REQ-62、AC-64；plan.md#3.2 `/api/v1/achievements`。
 */
@RestController
public class AchievementController {

    private final AchievementService achievementService;

    public AchievementController(AchievementService achievementService) {
        this.achievementService = achievementService;
    }

    /** 成果台账；year 缺省当前年。 */
    @GetMapping("/api/v1/achievements")
    public Result<List<AchievementVO>> achievements(@RequestParam(required = false) Integer year) {
        return Result.success(achievementService.achievements(year));
    }
}
