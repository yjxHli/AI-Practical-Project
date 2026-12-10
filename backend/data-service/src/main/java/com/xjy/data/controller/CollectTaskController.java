package com.xjy.data.controller;

import com.xjy.data.collect.CollectExecutor;
import com.xjy.data.model.CollectExecutionVO;
import com.xjy.data.model.CollectRunResult;
import com.xjy.data.model.CollectTaskCommand;
import com.xjy.data.model.CollectTaskStatsVO;
import com.xjy.data.model.CollectTaskVO;
import com.xjy.data.service.CollectTaskService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 采集任务配置接口（CRUD + 执行记录），仅转发，不含业务规则。
 * Implements: spec.md#REQ-75、AC-93；plan.md#3.2 /api/v1/collect-tasks、#1.4 AD-15。
 */
@RestController
@RequestMapping("/api/v1/collect-tasks")
public class CollectTaskController {

    private final CollectTaskService collectTaskService;
    private final CollectExecutor collectExecutor;

    public CollectTaskController(CollectTaskService collectTaskService,
                                 CollectExecutor collectExecutor) {
        this.collectTaskService = collectTaskService;
        this.collectExecutor = collectExecutor;
    }

    @GetMapping
    public Result<List<CollectTaskVO>> list() {
        return Result.success(collectTaskService.list());
    }

    /** 采集统计概览：启用任务数/今日执行次数/手工补录记录数。Implements: spec.md#REQ-75、AC-93。 */
    @GetMapping("/stats")
    public Result<CollectTaskStatsVO> stats() {
        return Result.success(collectTaskService.stats());
    }

    @PostMapping
    public Result<CollectTaskVO> create(@RequestBody CollectTaskCommand command,
                                        @RequestHeader(value = "X-User-Id", required = false)
                                        String createdBy) {
        return Result.success(collectTaskService.create(command, createdBy));
    }

    @PutMapping("/{id}")
    public Result<CollectTaskVO> update(@PathVariable long id,
                                        @RequestBody CollectTaskCommand command) {
        return Result.success(collectTaskService.update(id, command));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable long id) {
        collectTaskService.delete(id);
        return Result.success(null);
    }

    @GetMapping("/{id}/executions")
    public Result<List<CollectExecutionVO>> executions(@PathVariable long id) {
        return Result.success(collectTaskService.executions(id));
    }

    /** 手动触发采集：同步执行一次并返回生成的导入任务编号（停用任务返回空 runId）。 */
    @PostMapping("/{id}/run")
    public Result<CollectRunResult> run(@PathVariable long id) {
        return Result.success(new CollectRunResult(collectExecutor.execute(id)));
    }
}
