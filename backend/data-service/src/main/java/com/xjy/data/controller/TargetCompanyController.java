package com.xjy.data.controller;

import com.xjy.data.model.TargetCompanyImportResultVO;
import com.xjy.data.model.TargetCompanySummaryVO;
import com.xjy.data.stats.EnterpriseCoverageService;
import com.xjy.web.Result;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 【软数智云】目标企业清单维护接口：摘要与 Excel/CSV 全量替换导入。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2 `/dashboard/enterprise-coverage/target-list`。
 */
@RestController
@RequestMapping("/api/v1/dashboard/enterprise-coverage")
public class TargetCompanyController {

    private final EnterpriseCoverageService enterpriseCoverageService;

    public TargetCompanyController(EnterpriseCoverageService enterpriseCoverageService) {
        this.enterpriseCoverageService = enterpriseCoverageService;
    }

    /** 清单摘要：清单总数（覆盖率分母）、最近导入时间、分页记录核对。 */
    @GetMapping("/target-list")
    public Result<TargetCompanySummaryVO> targetList(
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(enterpriseCoverageService.targetList(page, pageSize));
    }

    /** Excel/CSV 导入目标企业清单：全量替换（先清空再写入，历史版本不留存）。 */
    @PostMapping(value = "/target-list/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<TargetCompanyImportResultVO> importTargetList(
        @RequestParam("file") MultipartFile file,
        @RequestHeader(value = "X-User-Id", required = false) String operator) throws IOException {
        return Result.success(enterpriseCoverageService.importTargetCompanies(
            file.getBytes(), file.getOriginalFilename(), operator));
    }
}
