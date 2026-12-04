package com.xjy.data.controller;

import com.xjy.data.model.DataQualityCardVO;
import com.xjy.data.service.DataQualityCardService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据覆盖与质量卡接口：数据来源仅有导入，质量评分为全局正式表口径（REQ-36 v2.22）。
 * Implements: spec.md#REQ-36、AC-38；plan.md#3.2 `/api/v1/dashboard/data-quality`。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DataQualityCardController {

    private final DataQualityCardService dataQualityCardService;

    public DataQualityCardController(DataQualityCardService dataQualityCardService) {
        this.dataQualityCardService = dataQualityCardService;
    }

    /** 导入渠道统计 + 质量评分百分比 + 最近导入任务 + 数据质量报告下载入口。 */
    @GetMapping("/data-quality")
    public Result<DataQualityCardVO> dataQuality() {
        return Result.success(dataQualityCardService.card());
    }
}
