package com.xjy.data.controller;

import com.xjy.data.model.JobFamilyCommand;
import com.xjy.data.service.JobFamilyService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 岗位族人工校正接口：仅开放岗位族校正，AI 协同/软数智云标记无写入口（INV-04）。
 * Implements: spec.md#REQ-11、AC-13、INV-04；plan.md#3.2 /api/v1/data/records/{id}/job-family。
 */
@RestController
@RequestMapping("/api/v1/data/records")
public class JobFamilyController {

    private final JobFamilyService jobFamilyService;

    public JobFamilyController(JobFamilyService jobFamilyService) {
        this.jobFamilyService = jobFamilyService;
    }

    @PutMapping("/{id}/job-family")
    public Result<Void> correct(@PathVariable long id,
                                @RequestBody(required = false) JobFamilyCommand command) {
        jobFamilyService.correct(id, command == null ? null : command.jobFamily());
        return Result.success(null);
    }
}
