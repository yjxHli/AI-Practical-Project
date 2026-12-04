package com.xjy.data.controller;

import com.xjy.data.model.SearchHitVO;
import com.xjy.data.service.GlobalSearchService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 全局检索接口（MySQL 直查过渡方案）。
 * Implements: plan.md#3.77.0 /api/v1/global/search；spec.md#REQ-40。
 */
@RestController
@RequestMapping("/api/v1/global")
public class GlobalSearchController {

    private final GlobalSearchService globalSearchService;

    public GlobalSearchController(GlobalSearchService globalSearchService) {
        this.globalSearchService = globalSearchService;
    }

    @GetMapping("/search")
    public Result<List<SearchHitVO>> search(@RequestParam(required = false) String keyword) {
        return Result.success(globalSearchService.search(keyword));
    }
}
