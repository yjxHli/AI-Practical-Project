package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.ReportCmd;
import com.xjy.data.model.ReportEntity;
import com.xjy.data.model.ReportVO;
import com.xjy.data.model.WindowVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 报告编制与报告库：模板生成/上传归档、RPT 编号、状态与版本口径。
 * Implements: spec.md#REQ-26、REQ-58、AC-32、AC-60；plan.md#3.2 `/api/v1/reports`。
 */
@Service
public class ReportService {

    private static final Set<String> FORMATS = Set.of("PDF", "EXCEL");
    private static final Set<String> VERSION_TAGS = Set.of("BRIEFING", "PUBLIC");
    private static final Set<String> SOURCE_TYPES = Set.of("TEMPLATE", "UPLOAD");
    private static final Set<String> TEMPLATE_TYPES = Set.of("ANNUAL", "QUARTER_ANALYSIS",
            "SUGGESTION", "WHITEPAPER");
    private static final Set<String> STATUSES = Set.of("PUBLISHED", "REVIEWING", "ARCHIVED");
    private static final Map<String, String> STATUS_LABELS = Map.of(
            "PUBLISHED", "已发布", "REVIEWING", "评审中", "ARCHIVED", "已存档");
    private static final Map<String, String> VERSION_LABELS = Map.of(
            "BRIEFING", "汇报版", "PUBLIC", "脱敏公开版");
    private static final Map<String, String> TEMPLATE_LABELS = Map.of(
            "ANNUAL", "年度汇总报告",
            "QUARTER_ANALYSIS", "季度岗位与技能热度分析报告",
            "SUGGESTION", "专业动态调整建议报告",
            "WHITEPAPER", "课程体系与技能图谱白皮书");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final ReportMapper reportMapper;
    private final ReportFileStorage fileStorage;
    private final AdjustmentWindowService adjustmentWindowService;
    private final ObjectMapper objectMapper;

    public ReportService(ReportMapper reportMapper, ReportFileStorage fileStorage,
                         AdjustmentWindowService adjustmentWindowService,
                         ObjectMapper objectMapper) {
        this.reportMapper = reportMapper;
        this.fileStorage = fileStorage;
        this.adjustmentWindowService = adjustmentWindowService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ReportVO create(ReportCmd cmd) {
        if (cmd == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "报告编制参数不能为空");
        }
        String reportName = requireText(cmd.reportName(), "报告名称");
        String format = normalize(cmd.format(), FORMATS, "报告格式");
        String versionTag = normalize(cmd.versionTag(), VERSION_TAGS, "报告版本");
        String sourceType = normalize(cmd.sourceType(), SOURCE_TYPES, "报告来源");
        Integer pageCount = cmd.pageCount() == null ? 1 : cmd.pageCount();
        if (pageCount < 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "页数不能为负数");
        }
        String templateType = null;
        boolean preliminaryApproved = false;
        String approvedAt = null;
        if ("TEMPLATE".equals(sourceType)) {
            templateType = normalize(cmd.templateType(), TEMPLATE_TYPES, "报告模板类型");
            if ("ANNUAL".equals(templateType) || "SUGGESTION".equals(templateType)) {
                WindowVO window = requireAdjustmentReviewCompleted();
                preliminaryApproved = true;
                approvedAt = ReportReviewProgressFactory.lastReviewTime(window);
            }
        }
        String reportCode = nextReportCode();
        StoredFile stored = "TEMPLATE".equals(sourceType)
                ? generateTemplate(reportCode, cmd.reportName().trim(), cmd, versionTag, templateType)
                : archiveUpload(reportCode, cmd);

        ReportEntity entity = new ReportEntity();
        entity.setReportCode(reportCode);
        entity.setReportName(reportName);
        entity.setFormat(format);
        entity.setFileSize(stored.size());
        entity.setReportStatus("REVIEWING");
        entity.setVersionTag(versionTag);
        entity.setSummary(trimToNull(cmd.summary()));
        entity.setCoverPeriod(trimToNull(cmd.coverPeriod()));
        entity.setPageCount(pageCount);
        entity.setObjectKey(stored.objectKey());
        entity.setReviewProgressJson(ReportReviewProgressFactory.initialJson(
                objectMapper, preliminaryApproved, approvedAt));
        entity.setCreatedAt(LocalDateTime.now());
        reportMapper.insert(entity);
        linkSuggestions(entity.getId(), cmd.suggestionIds());
        return toVO(entity);
    }

    /** 报告编制时手动多选建议：逐条写入关联表，建议不存在时整体回滚并显式 400。 */
    private void linkSuggestions(Long reportId, List<Long> suggestionIds) {
        if (suggestionIds == null || suggestionIds.isEmpty()) {
            return;
        }
        for (Long suggestionId : new LinkedHashSet<>(suggestionIds)) {
            if (suggestionId == null) {
                continue;
            }
            if (reportMapper.insertSuggestionLink(reportId, suggestionId) != 1) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "关联建议不存在: " + suggestionId);
            }
        }
    }

    public PageVO<ReportVO> list(String status) {
        // status 缺省/空白表示不筛选（前端“全部状态”不应传空值触发 400）。
        String statusCode = status == null || status.isBlank()
                ? null : normalize(status, STATUSES, "报告状态");
        List<ReportVO> records = reportMapper.list(statusCode).stream().map(this::toVO).toList();
        return new PageVO<>(records, records.size());
    }

    public ReportVO toVO(ReportEntity entity) {
        return new ReportVO(entity.getId(), entity.getReportCode(), entity.getReportName(),
                entity.getFormat(), entity.getReportStatus(),
                STATUS_LABELS.getOrDefault(entity.getReportStatus(), entity.getReportStatus()),
                entity.getVersionTag(),
                VERSION_LABELS.getOrDefault(entity.getVersionTag(), entity.getVersionTag()),
                entity.getSummary(), entity.getCoverPeriod(), entity.getPageCount(),
                entity.getFileSize(), entity.getCreatedAt());
    }

    private StoredFile generateTemplate(String reportCode, String reportName, ReportCmd cmd,
                                        String versionTag, String templateType) {
        int year = cmd.year() == null ? LocalDate.now().getYear() : cmd.year();
        if (year < 2000 || year > 2100) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "报告年度不合法: " + year);
        }
        StringBuilder body = new StringBuilder()
                .append(reportName).append('\n')
                .append("模板类型：").append(TEMPLATE_LABELS.get(templateType)).append('\n')
                .append("版本：").append(VERSION_LABELS.get(versionTag)).append('\n')
                .append("覆盖周期：").append(trimToNull(cmd.coverPeriod()) == null ? "未指定"
                        : cmd.coverPeriod().trim()).append('\n')
                .append("年度：").append(year).append('\n')
                .append("生成时间：").append(LocalDateTime.now()).append('\n')
                .append("摘要：").append(trimToNull(cmd.summary()) == null ? "无" : cmd.summary().trim())
                .append('\n')
                .append("目录：\n1. 封面\n2. 摘要\n3. 年度统计\n4. 建设成效\n5. 评审与归档\n");
        byte[] content = body.toString().getBytes(StandardCharsets.UTF_8);
        String objectKey = fileStorage.save(reportCode, reportCode + ".txt", content);
        return new StoredFile(objectKey, (long) content.length);
    }

    /** 年度/建议类报告前置门槛：调整窗口四级评审必须完成。 */
    private WindowVO requireAdjustmentReviewCompleted() {
        WindowVO window;
        try {
            window = adjustmentWindowService.window();
        } catch (ApiException ex) {
            if (ex.getErrorCode() == ErrorCode.NOT_FOUND) {
                throw new ApiException(ErrorCode.CONFLICT,
                        "尚未配置调整窗口，不能编制年度/建议类报告");
            }
            throw ex;
        }
        if (!"评审完成".equals(window.currentStage())) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "专业调整建议尚未完成四级评审，不能编制年度/建议类报告");
        }
        return window;
    }

    private StoredFile archiveUpload(String reportCode, ReportCmd cmd) {
        String fileName = requireText(cmd.fileName(), "上传文件名");
        String base64 = requireText(cmd.fileContentBase64(), "上传文件内容");
        byte[] content;
        try {
            content = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "上传文件内容不是合法 Base64");
        }
        if (content.length == 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "上传文件内容为空");
        }
        String objectKey = fileStorage.save(reportCode, fileName, content);
        return new StoredFile(objectKey, (long) content.length);
    }

    private String nextReportCode() {
        String prefix = "RPT-" + LocalDate.now().format(DAY) + "-";
        long seq = reportMapper.countByCodePrefix(prefix) + 1;
        return prefix + String.format("%03d", seq);
    }

    private static String requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, label + "不能为空");
        }
        return value.trim();
    }

    private static String normalize(String value, Set<String> allowed, String label) {
        String normalized = requireText(value, label).toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, label + "不支持: " + value);
        }
        return normalized;
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private record StoredFile(String objectKey, Long size) {
    }
}
