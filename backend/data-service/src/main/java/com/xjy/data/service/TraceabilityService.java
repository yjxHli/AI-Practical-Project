package com.xjy.data.service;

import com.xjy.data.mapper.JobRecordMapper;
import com.xjy.data.model.TraceabilityVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;

/**
 * 数据溯源核对：按记录返回来源渠道/采集导入时间/原始链接；历史数据缺失字段显式展示“未提供”，不伪造来源。
 * Implements: spec.md#REQ-03、REQ-75、AC-95；plan.md#2.2 数据溯源设计。
 */
@Service
public class TraceabilityService {

    private static final String NOT_PROVIDED = "未提供";
    private static final DateTimeFormatter COLLECTED_AT_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JobRecordMapper jobRecordMapper;

    public TraceabilityService(JobRecordMapper jobRecordMapper) {
        this.jobRecordMapper = jobRecordMapper;
    }

    public TraceabilityVO find(long recordId) {
        JobRecordMapper.TraceabilityRow row = jobRecordMapper.findTraceability(recordId);
        if (row == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "岗位记录不存在: " + recordId);
        }
        return new TraceabilityVO(row.id(), display(row.sourceChannel()),
                row.collectedAt() == null ? NOT_PROVIDED : row.collectedAt().format(COLLECTED_AT_FORMAT),
                display(row.sourceUrl()));
    }

    private static String display(String value) {
        return value == null || value.isBlank() ? NOT_PROVIDED : value;
    }
}
