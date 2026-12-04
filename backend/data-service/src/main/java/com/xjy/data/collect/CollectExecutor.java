package com.xjy.data.collect;

import com.xjy.data.mapper.CollectTaskMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.CollectTask;
import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.MappingConfirmCommand;
import com.xjy.data.model.MappingRuleVO;
import com.xjy.data.model.MappingViewVO;
import com.xjy.data.service.ImportTaskService;
import com.xjy.data.service.MappingConfirmService;
import com.xjy.data.service.MappingViewService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 定时采集执行：下载文件 → 创建导入任务 → 自动映射确认 → 复用校验入库链路（含判重）；
 * 失败显式落执行记录（collect_status=FAILED + error_message），可再次触发重试。
 * 增量判重由导入链路的唯一键判重在入库时保证，本类不重复实现。
 * Implements: spec.md#REQ-75、AC-93、INV-07；plan.md#1.4 AD-15、#4.4。
 */
@Service
public class CollectExecutor {

    private final CollectTaskMapper collectTaskMapper;
    private final FileFetchClient fileFetchClient;
    private final ImportTaskService importTaskService;
    private final MappingViewService mappingViewService;
    private final MappingConfirmService mappingConfirmService;
    private final ImportTaskMapper importTaskMapper;

    public CollectExecutor(CollectTaskMapper collectTaskMapper, FileFetchClient fileFetchClient,
                           ImportTaskService importTaskService,
                           MappingViewService mappingViewService,
                           MappingConfirmService mappingConfirmService,
                           ImportTaskMapper importTaskMapper) {
        this.collectTaskMapper = collectTaskMapper;
        this.fileFetchClient = fileFetchClient;
        this.importTaskService = importTaskService;
        this.mappingViewService = mappingViewService;
        this.mappingConfirmService = mappingConfirmService;
        this.importTaskMapper = importTaskMapper;
    }

    /** 执行单个采集任务并返回本次导入任务编号（停用任务显式跳过，返回 null）。 */
    public Long execute(long collectTaskId) {
        CollectTask task = collectTaskMapper.findById(collectTaskId);
        if (task == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "采集任务不存在: " + collectTaskId);
        }
        if (!Boolean.TRUE.equals(task.getEnabled())) {
            return null;
        }

        Long importTaskId = null;
        try {
            FileFetchClient.FetchedFile fetched = fileFetchClient.fetch(task.getTargetUrl());
            ImportTaskVO created = importTaskService.createFromCollect(fetched.path(),
                    fetched.fileName(), fetched.size(), task.getId(), task.getSourceChannel());
            importTaskId = created.id();

            MappingViewVO view = mappingViewService.automatch(importTaskId);
            mappingConfirmService.confirm(importTaskId, buildCommand(view));
            importTaskMapper.markCollectSuccess(importTaskId, fetched.size());
        } catch (RuntimeException ex) {
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            if (importTaskId == null) {
                importTaskService.createFailedCollectTask(task.getId(), task.getSourceChannel(), message);
            } else {
                importTaskMapper.markCollectFailure(importTaskId, message);
            }
            throw ex;
        }
        return importTaskId;
    }

    /**
     * 调度入口：逐个执行启用任务；单个失败不阻断其余任务，结束后按失败数显式抛错（不静默）。
     */
    public void executeEnabled() {
        int failures = 0;
        for (CollectTask task : collectTaskMapper.findAll()) {
            if (!Boolean.TRUE.equals(task.getEnabled())) {
                continue;
            }
            try {
                execute(task.getId());
            } catch (RuntimeException ex) {
                failures++;
            }
        }
        if (failures > 0) {
            throw new IllegalStateException("采集任务执行失败 " + failures + " 个，详见各任务执行记录");
        }
    }

    /** 自动映射：未识别字段或缺省企业行业无法自动确认时显式失败，不静默跳过。 */
    private static MappingConfirmCommand buildCommand(MappingViewVO view) {
        List<MappingConfirmCommand.Rule> rules = new ArrayList<>();
        for (MappingRuleVO rule : view.rules()) {
            if (rule.targetField() == null || rule.targetField().isBlank()) {
                throw new IllegalStateException("自动映射失败，存在未识别字段：" + rule.sourceCol());
            }
            rules.add(new MappingConfirmCommand.Rule(rule.sourceCol(), rule.targetField(), true));
        }
        List<MappingConfirmCommand.Industry> industries = new ArrayList<>();
        for (MappingViewVO.CompanyIndustryView company : view.companyIndustries()) {
            if (company.matchedIndustry() == null || company.matchedIndustry().isBlank()) {
                throw new IllegalStateException("采集任务存在缺省企业行业需人工确认："
                        + company.companyName());
            }
            industries.add(new MappingConfirmCommand.Industry(company.companyName(),
                    company.matchedIndustry(), true));
        }
        return new MappingConfirmCommand(rules, industries);
    }
}
