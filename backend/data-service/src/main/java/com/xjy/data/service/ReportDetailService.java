package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.ReportDetailVO;
import com.xjy.data.model.ReportDetailVO.Cover;
import com.xjy.data.model.ReportDetailVO.MetricCard;
import com.xjy.data.model.ReportEntity;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 报告在线阅读与状态流转：封面/目录/摘要/指标卡；四态合法流转校验。
 * Implements: spec.md#REQ-58、AC-60；plan.md#3.2 `/api/v1/reports/{id}`。
 */
@Service
public class ReportDetailService {

    private static final Set<String> STATUSES = Set.of("PUBLISHED", "REVIEWING", "ARCHIVED");
    private static final Map<String, String> STATUS_LABELS = Map.of(
            "PUBLISHED", "已发布", "REVIEWING", "评审中", "ARCHIVED", "已存档");
    private static final Map<String, String> VERSION_LABELS = Map.of(
            "BRIEFING", "汇报版", "PUBLIC", "脱敏公开版");
    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            "REVIEWING", Set.of("PUBLISHED", "ARCHIVED"),
            "PUBLISHED", Set.of("ARCHIVED"),
            "ARCHIVED", Set.of());
    private static final List<String> CATALOG = List.of(
            "封面", "摘要", "年度统计", "建设成效", "评审与归档");

    private final ReportMapper reportMapper;
    private final ObjectMapper objectMapper;

    public ReportDetailService(ReportMapper reportMapper, ObjectMapper objectMapper) {
        this.reportMapper = reportMapper;
        this.objectMapper = objectMapper;
    }

    public ReportDetailVO detail(long id) {
        ReportEntity entity = requireReport(id);
        List<MetricCard> metrics = List.of(
                new MetricCard("页数", entity.getPageCount() == null ? "无数据"
                        : String.valueOf(entity.getPageCount())),
                new MetricCard("文件大小", formatSize(entity.getFileSize())),
                new MetricCard("评审阶段", STATUS_LABELS.getOrDefault(entity.getReportStatus(),
                        entity.getReportStatus())),
                new MetricCard("专家意见", String.valueOf(opinionCount(entity.getReviewOpinionsJson()))));
        return new ReportDetailVO(entity.getId(), entity.getReportCode(), entity.getReportName(),
                entity.getFormat(), entity.getReportStatus(),
                STATUS_LABELS.getOrDefault(entity.getReportStatus(), entity.getReportStatus()),
                entity.getVersionTag(),
                VERSION_LABELS.getOrDefault(entity.getVersionTag(), entity.getVersionTag()),
                entity.getSummary(), entity.getCoverPeriod(), entity.getPageCount(),
                entity.getFileSize(), entity.getCreatedAt(),
                new Cover(entity.getReportName(), entity.getCoverPeriod(),
                        VERSION_LABELS.getOrDefault(entity.getVersionTag(), entity.getVersionTag()),
                        entity.getCreatedAt()),
                CATALOG, metrics);
    }

    public void updateStatus(long id, String status) {
        ReportEntity entity = requireReport(id);
        if (status == null || status.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "报告状态不能为空");
        }
        String target = status.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(target)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "报告状态不支持: " + status);
        }
        Set<String> allowed = TRANSITIONS.getOrDefault(entity.getReportStatus(), Set.of());
        if (!allowed.contains(target)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "报告状态不能由 " + entity.getReportStatus() + " 流转为 " + target);
        }
        if (reportMapper.updateStatus(id, target) == 0) {
            throw new ApiException(ErrorCode.CONFLICT, "报告状态更新冲突，请刷新后重试");
        }
    }

    private ReportEntity requireReport(long id) {
        ReportEntity entity = reportMapper.findById(id);
        if (entity == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "报告不存在: " + id);
        }
        return entity;
    }

    private int opinionCount(String opinionsJson) {
        if (opinionsJson == null || opinionsJson.isBlank()) {
            return 0;
        }
        try {
            return objectMapper.readTree(opinionsJson).size();
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("报告评审意见数据损坏", ex);
        }
    }

    private static String formatSize(Long size) {
        if (size == null) {
            return "无数据";
        }
        if (size < 1024) {
            return size + " B";
        }
        if (size < 1024 * 1024) {
            return BigDecimal.valueOf(size / 1024.0).setScale(1, RoundingMode.HALF_UP) + " KB";
        }
        return BigDecimal.valueOf(size / (1024.0 * 1024.0))
                .setScale(1, RoundingMode.HALF_UP) + " MB";
    }
}
