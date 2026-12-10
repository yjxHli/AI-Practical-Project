package com.xjy.data.service;

import com.xjy.data.model.DashboardExportCmd;
import com.xjy.data.model.ExportFile;
import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.StatsCalculator.ChangeRate;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 看板统计报告导出：复用 DashboardService 岗位需求统计口径（INV-06），输出 PDF/Excel 文件流。
 * 当前筛选无数据时显式提示且不生成空文件。
 * Implements: spec.md#REQ-73、AC-90；plan.md#3.2 `/api/v1/dashboard/export`。
 */
@Service
public class DashboardExportService {

    private static final Map<String, String> FAMILY_LABELS = Map.of(
            "SOFTWARE_RD", "软件研发",
            "DATA_AI", "数据与 AI",
            "TEST_OPS", "测试运维",
            "PRODUCT_DESIGN", "产品设计");

    private final DashboardService dashboardService;
    private final ExportRenderer exportRenderer;

    public DashboardExportService(DashboardService dashboardService,
                                  ExportRenderer exportRenderer) {
        this.dashboardService = dashboardService;
        this.exportRenderer = exportRenderer;
    }

    public ExportFile export(DashboardExportCmd cmd) {
        if (cmd == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "看板导出参数不能为空");
        }
        String format = normalizeFormat(cmd.format());
        DashboardFilter filter = new DashboardFilter(
                DashboardFilter.parsePeriodType(cmd.periodType()), cmd.periodValue(),
                cmd.region(), cmd.industry(), cmd.jobFamily());
        JobDemandCardVO card = dashboardService.jobDemand(filter);
        if (card.totalJobs() == 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "当前筛选条件下无统计数据，未生成导出文件");
        }

        List<String[]> entries = new ArrayList<>();
        entries.add(new String[]{"统计周期", filter.periodValue()});
        entries.add(new String[]{"区域", filter.allYangtzeDelta() ? "长三角全域" : filter.region()});
        entries.add(new String[]{"行业", textOrAll(filter.industry(), "全部行业")});
        entries.add(new String[]{"岗位族", filter.jobFamily() == null
                ? "全部岗位族" : FAMILY_LABELS.getOrDefault(filter.jobFamily(), filter.jobFamily())});
        entries.add(new String[]{"岗位需求总量（去重）", String.valueOf(card.totalJobs())});
        entries.add(new String[]{"同比", rate(card.yoy())});
        entries.add(new String[]{"环比", rate(card.periodOverPeriod())});
        entries.add(new String[]{"数据口径", card.dataScopeLabel()});

        String title = "产业数据看板统计报告（" + filter.periodValue() + "）";
        return render(format, title, "dashboard-" + filter.periodValue(), entries);
    }

    private ExportFile render(String format, String title, String baseName, List<String[]> entries) {
        if ("PDF".equals(format)) {
            List<String> lines = entries.stream()
                    .map(entry -> entry[0] + "：" + entry[1])
                    .toList();
            return new ExportFile(baseName + ".pdf", ExportRenderer.PDF_CONTENT_TYPE,
                    exportRenderer.pdf(title, lines));
        }
        List<String> headers = List.of("统计项", "数值");
        List<List<String>> rows = entries.stream()
                .map(entry -> List.of(entry[0], entry[1]))
                .toList();
        return new ExportFile(baseName + ".xlsx", ExportRenderer.EXCEL_CONTENT_TYPE,
                exportRenderer.excel("看板统计报告", headers, rows));
    }

    private static String rate(ChangeRate rate) {
        if (rate == null || !rate.computable() || rate.percent() == null) {
            return "不可计算";
        }
        return BigDecimal.valueOf(rate.percent()).setScale(1, RoundingMode.HALF_UP) + "%";
    }

    private static String textOrAll(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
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
