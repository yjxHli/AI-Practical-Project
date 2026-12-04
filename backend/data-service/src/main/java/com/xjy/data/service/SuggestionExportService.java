package com.xjy.data.service;

import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.ExportFile;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionExportCmd;
import com.xjy.data.model.SuggestionItemVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 专业调整建议报告导出：建议清单（类型/状态/责任单位/影响范围）与依据，PDF/Excel 文件流。
 * 与建议清单页面同口径（SuggestionMapper.list + 展示装配）；无建议时显式提示不生成空文件；
 * 只读导出，不提供任何写入口。
 * Implements: spec.md#REQ-73、AC-91；plan.md#3.2 `/api/v1/suggestions/export`。
 */
@Service
public class SuggestionExportService {

    private static final Set<String> TYPE_CODES = Set.of("DIRECTION", "COURSE_CONTENT",
            "SKILL_POINT");
    private static final Set<String> STATUS_CODES = Set.of("PENDING", "CONFIRMED", "ARCHIVED");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final List<String> HEADERS = List.of("建议编号", "类型", "优先级", "建议描述",
            "数据标签", "依据", "状态", "责任单位", "影响范围");

    private final SuggestionMapper suggestionMapper;
    private final SuggestionItemAssembler assembler;
    private final ExportRenderer exportRenderer;

    public SuggestionExportService(SuggestionMapper suggestionMapper,
                                   SuggestionItemAssembler assembler,
                                   ExportRenderer exportRenderer) {
        this.suggestionMapper = suggestionMapper;
        this.assembler = assembler;
        this.exportRenderer = exportRenderer;
    }

    public ExportFile export(SuggestionExportCmd cmd) {
        if (cmd == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "建议导出参数不能为空");
        }
        String format = normalizeFormat(cmd.format());
        if (cmd.reportId() != null) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "暂不支持按报告关联导出建议（建议数据无报告关联字段）");
        }
        String type = normalize(cmd.type(), TYPE_CODES, "建议类型");
        String status = normalize(cmd.status(), STATUS_CODES, "建议状态");

        List<SuggestionItemVO> items = suggestionMapper.list(type, status).stream()
                .map(row -> toItem(row))
                .toList();
        if (items.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "当前筛选条件下无可导出的建议，未生成导出文件");
        }

        List<List<String>> rows = items.stream().map(SuggestionExportService::toRow).toList();
        String baseName = "suggestions-" + LocalDate.now().format(DAY);
        if ("PDF".equals(format)) {
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) {
                SuggestionItemVO item = items.get(i);
                lines.add((i + 1) + ". " + item.adjNo() + "（" + item.type()
                        + "·优先级 " + item.priority() + "）");
                lines.add("建议描述：" + item.description());
                lines.add("数据标签：" + tags(item));
                lines.add("依据：" + textOrNone(item.source()));
                lines.add("状态：" + item.status() + "；责任单位：" + textOrNone(item.owner())
                        + "；影响范围：" + textOrNone(item.impact()));
                lines.add(" ");
            }
            return new ExportFile(baseName + ".pdf", ExportRenderer.PDF_CONTENT_TYPE,
                    exportRenderer.pdf("专业调整建议报告", lines));
        }
        return new ExportFile(baseName + ".xlsx", ExportRenderer.EXCEL_CONTENT_TYPE,
                exportRenderer.excel("建议清单", HEADERS, rows));
    }

    private SuggestionItemVO toItem(SuggestionEntity row) {
        return assembler.toItem(row, row.getStatus(),
                row.getVersion() == null ? 1 : row.getVersion());
    }

    private static List<String> toRow(SuggestionItemVO item) {
        return List.of(item.adjNo(), textOrNone(item.type()), textOrNone(item.priority()),
                textOrNone(item.description()), tags(item), textOrNone(item.source()),
                textOrNone(item.status()), textOrNone(item.owner()), textOrNone(item.impact()));
    }

    private static String tags(SuggestionItemVO item) {
        return item.dataTags() == null || item.dataTags().isEmpty()
                ? "无" : item.dataTags().stream().collect(Collectors.joining("、"));
    }

    private static String textOrNone(String value) {
        return value == null || value.isBlank() ? "无" : value;
    }

    private static String normalize(String value, Set<String> allowed, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, label + "不支持: " + value);
        }
        return normalized;
    }

    private static String normalizeFormat(String format) {
        if (format == null || format.isBlank()) {
            return "PDF";
        }
        String normalized = format.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "PDF" -> "PDF";
            case "EXCEL", "XLSX", "XLS" -> "EXCEL";
            default -> throw new ApiException(ErrorCode.PARAM_INVALID,
                    "仅支持 PDF/Excel 导出，不支持该格式: " + format);
        };
    }
}
