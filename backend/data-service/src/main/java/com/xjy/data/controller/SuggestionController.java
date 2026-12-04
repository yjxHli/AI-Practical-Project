package com.xjy.data.controller;

import com.xjy.data.model.SuggestionGenCmd;
import com.xjy.data.model.SuggestionItemVO;
import com.xjy.data.model.SuggestionTaskAcceptedVO;
import com.xjy.data.model.TaskProgressVO;
import com.xjy.data.service.SuggestionAdoptService;
import com.xjy.data.service.SuggestionGenerateService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 专业调整建议生成与进度接口（异步执行+进度轮询，NFR-04）。
 * Implements: spec.md#REQ-19、REQ-20、AC-24、AC-25；plan.md#3.2 `/suggestions/generate`、`/tasks/{taskId}`。
 */
@RestController
@RequestMapping("/api/v1/suggestions")
public class SuggestionController {

    private final SuggestionGenerateService suggestionGenerateService;
    private final SuggestionAdoptService suggestionAdoptService;

    public SuggestionController(SuggestionGenerateService suggestionGenerateService,
                                SuggestionAdoptService suggestionAdoptService) {
        this.suggestionGenerateService = suggestionGenerateService;
        this.suggestionAdoptService = suggestionAdoptService;
    }

    @PostMapping("/generate")
    public Result<SuggestionTaskAcceptedVO> generate(@RequestBody SuggestionGenCmd command) {
        return Result.success(suggestionGenerateService.generate(command));
    }

    @GetMapping("/tasks/{taskId}")
    public Result<TaskProgressVO> progress(@PathVariable String taskId) {
        return Result.success(suggestionGenerateService.progress(taskId));
    }

    @PostMapping("/{id}/adopt")
    public Result<SuggestionItemVO> adopt(@PathVariable long id) {
        return Result.success(suggestionAdoptService.adopt(id));
    }
}
