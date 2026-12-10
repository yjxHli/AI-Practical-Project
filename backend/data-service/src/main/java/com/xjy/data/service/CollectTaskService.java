package com.xjy.data.service;

import com.xjy.data.mapper.CollectTaskMapper;
import com.xjy.data.mapper.DataQualityCardMapper;
import com.xjy.data.model.CollectExecutionVO;
import com.xjy.data.model.CollectTask;
import com.xjy.data.model.CollectTaskCommand;
import com.xjy.data.model.CollectTaskStatsVO;
import com.xjy.data.model.CollectTaskVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * 采集任务配置：CRUD、非法配置显式拒绝、执行记录查询（仅模板/文件拉取，无爬虫）。
 * Implements: spec.md#REQ-75、AC-93；plan.md#1.4 AD-15；db-design.md#TABLE-41、CK-18。
 */
@Service
public class CollectTaskService {

    private static final Set<String> SOURCE_TYPES = Set.of("TEMPLATE", "FILE");
    private static final Set<String> FREQUENCIES = Set.of("DAILY", "WEEKLY", "MONTHLY");

    private final CollectTaskMapper collectTaskMapper;
    private final DataQualityCardMapper dataQualityCardMapper;
    private final Clock clock;

    public CollectTaskService(CollectTaskMapper collectTaskMapper,
                              DataQualityCardMapper dataQualityCardMapper, Clock clock) {
        this.collectTaskMapper = collectTaskMapper;
        this.dataQualityCardMapper = dataQualityCardMapper;
        this.clock = clock;
    }

    public List<CollectTaskVO> list() {
        return collectTaskMapper.findAll().stream().map(CollectTaskService::toVO).toList();
    }

    /**
     * 采集统计概览：启用任务数 + 今日执行次数（服务器当天 00:00 起）+ 手工补录记录数
     * （复用数据质量卡统计口径）。Implements: spec.md#REQ-75、AC-93。
     */
    public CollectTaskStatsVO stats() {
        LocalDate today = LocalDate.now(clock);
        return new CollectTaskStatsVO(collectTaskMapper.countEnabled(),
                collectTaskMapper.countExecutionsSince(today.atStartOfDay()),
                dataQualityCardMapper.countManualRecords());
    }

    public CollectTaskVO create(CollectTaskCommand command, String createdBy) {
        validate(command);
        if (createdBy == null || createdBy.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "缺少创建人（X-User-Id）");
        }
        CollectTask task = new CollectTask();
        apply(task, command);
        task.setCreatedBy(createdBy.trim());
        collectTaskMapper.insert(task);
        return toVO(task);
    }

    public CollectTaskVO update(long id, CollectTaskCommand command) {
        validate(command);
        CollectTask task = requireTask(id);
        apply(task, command);
        collectTaskMapper.update(task);
        return toVO(task);
    }

    public void delete(long id) {
        requireTask(id);
        collectTaskMapper.deleteById(id);
    }

    public List<CollectExecutionVO> executions(long id) {
        requireTask(id);
        return collectTaskMapper.findExecutions(id);
    }

    private CollectTask requireTask(long id) {
        CollectTask task = collectTaskMapper.findById(id);
        if (task == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "采集任务不存在: " + id);
        }
        return task;
    }

    /** 校验配置：名称/渠道必填，来源类型与频率受 CK-18 约束，文件拉取必须提供目标地址。 */
    private void validate(CollectTaskCommand command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "采集任务配置不能为空");
        }
        if (command.taskName() == null || command.taskName().isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "采集任务名称不能为空");
        }
        if (command.sourceChannel() == null || command.sourceChannel().isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "来源渠道不能为空");
        }
        if (command.sourceType() == null || !SOURCE_TYPES.contains(command.sourceType())) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "来源类型仅支持 TEMPLATE/FILE，无爬虫： " + command.sourceType());
        }
        if (command.frequency() == null || !FREQUENCIES.contains(command.frequency())) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "执行频率仅支持 DAILY/WEEKLY/MONTHLY：" + command.frequency());
        }
        if ("FILE".equals(command.sourceType())
                && (command.targetUrl() == null || command.targetUrl().isBlank())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件拉取任务必须提供目标地址");
        }
    }

    private static void apply(CollectTask task, CollectTaskCommand command) {
        task.setTaskName(command.taskName().trim());
        task.setSourceChannel(command.sourceChannel().trim());
        task.setSourceType(command.sourceType());
        task.setTargetUrl(command.targetUrl() == null || command.targetUrl().isBlank()
                ? null : command.targetUrl().trim());
        task.setFrequency(command.frequency());
        task.setIncremental(command.incremental() == null || command.incremental());
        task.setEnabled(command.enabled() == null || command.enabled());
    }

    private static CollectTaskVO toVO(CollectTask task) {
        return new CollectTaskVO(task.getId(), task.getTaskName(), task.getSourceChannel(),
                task.getSourceType(), task.getTargetUrl(), task.getFrequency(),
                Boolean.TRUE.equals(task.getIncremental()), Boolean.TRUE.equals(task.getEnabled()),
                task.getCreatedBy());
    }
}
