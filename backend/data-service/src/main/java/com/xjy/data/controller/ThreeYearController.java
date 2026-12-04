package com.xjy.data.controller;

import com.xjy.data.model.ThreeYearVO;
import com.xjy.data.service.ThreeYearService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 近三年建设成效。
 * Implements: spec.md#REQ-60、AC-62；plan.md#3.2 `/api/v1/reports/three-year`。
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ThreeYearController {

    private final ThreeYearService threeYearService;

    public ThreeYearController(ThreeYearService threeYearService) {
        this.threeYearService = threeYearService;
    }

    @GetMapping("/three-year")
    public Result<ThreeYearVO> threeYear() {
        return Result.success(threeYearService.threeYear());
    }
}
