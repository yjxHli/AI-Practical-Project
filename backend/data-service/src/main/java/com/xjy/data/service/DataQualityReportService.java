package com.xjy.data.service;

import com.xjy.data.mapper.DataQualityReportMapper;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 数据质量报告生成：只读统计 + CSV 文件生成，落本地磁盘文件存储；文件名含时间戳与随机段，不覆盖历史；
 * 生成失败显式报错且不产出半文件；内容含质量评分口径与 REQ-06 四项质量指标口径说明。
 * Implements: spec.md#REQ-36、AC-38、REQ-06；plan.md#3.2 /api/v1/data/reports/data-quality、AD-12。
 */
@Service
public class DataQualityReportService {

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String[] HEADERS = {"指标", "数值", "口径说明"};

    private final DataQualityReportMapper dataQualityReportMapper;
    private final Clock clock;
    private final Path reportDir;

    public DataQualityReportService(DataQualityReportMapper dataQualityReportMapper, Clock clock,
                                    @Value("${file.storage.report-dir:./data/storage/reports}")
                                    String reportDir) {
        this.dataQualityReportMapper = dataQualityReportMapper;
        this.clock = clock;
        this.reportDir = Path.of(reportDir);
    }

    public ReportFile generate() {
        long totalRecords = dataQualityReportMapper.countFormalRecords();
        long softwareJobs = dataQualityReportMapper.countSoftwareJobs();
        LocalDateTime now = LocalDateTime.now(clock);
        byte[] content = buildCsv(totalRecords, softwareJobs, now).getBytes(StandardCharsets.UTF_8);
        String fileName = "data-quality-report-" + FILE_TIME.format(now) + "-"
                + UUID.randomUUID().toString().substring(0, 8) + ".csv";
        Path target = writeAtomically(fileName, content);
        return new ReportFile(fileName, target, content);
    }

    private Path writeAtomically(String fileName, byte[] content) {
        Path temp = null;
        try {
            Files.createDirectories(reportDir);
            temp = Files.createTempFile(reportDir, ".data-quality-report-", ".tmp");
            Files.write(temp, content);
            Path target = reportDir.resolve(fileName);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, target);
            }
            return target;
        } catch (IOException ex) {
            deleteQuietly(temp);
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "数据质量报告生成失败：" + ex.getMessage());
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            throw new UncheckedIOException("数据质量报告临时文件清理失败: " + path, ex);
        }
    }

    private static String buildCsv(long totalRecords, long softwareJobs, LocalDateTime now) {
        StringBuilder csv = new StringBuilder();
        appendRow(csv, HEADERS);
        appendRow(csv, new String[]{"正式表记录总数", String.valueOf(totalRecords),
                "正式表 job_record 全部记录数（不含校验失败/废弃，含重复标记与未打标记录；REQ-36 v2.22）"});
        appendRow(csv, new String[]{"软件相关岗位数", String.valueOf(softwareJobs),
                "四个岗位族全部有效职位（去重且已打岗位族并完成打标；INV-02）"});
        appendRow(csv, new String[]{"数据质量评分", score(softwareJobs, totalRecords),
                "软件相关岗位数 ÷ 正式表全部记录数 × 100%，保留 1 位小数（REQ-36/GAP-04）"});
        appendRow(csv, new String[]{"必填字段完整率", "-",
                "必填字段全部有值的记录数 ÷ 总记录数（REQ-06，按导入批次口径）"});
        appendRow(csv, new String[]{"重复职位识别数量", "-",
                "命中“公司 + 岗位名称”重复判定的记录数（REQ-06）"});
        appendRow(csv, new String[]{"异常薪资范围数量", "-",
                "月薪缺失或非数值的记录数；本期不设薪资区间阈值（REQ-06）"});
        appendRow(csv, new String[]{"技能标签归一化完整度", "-",
                "已映射标准技能标签的原始技能标签数（去重）÷ 本次导入原始技能标签总数（去重）；"
                        + "打标未完成显示“标注进行中”（REQ-06/INV-09）"});
        appendRow(csv, new String[]{"生成时间", DISPLAY_TIME.format(now), "报告生成时间"});
        return csv.toString();
    }

    /** 百分比保留 1 位小数；分母为 0 时显式返回 0.0%。 */
    private static String score(long part, long total) {
        if (total <= 0) {
            return "0.0%";
        }
        return BigDecimal.valueOf(part * 100.0 / total)
                .setScale(1, RoundingMode.HALF_UP) + "%";
    }

    private static void appendRow(StringBuilder csv, String[] cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(csvCell(cells[i]));
        }
        csv.append('\n');
    }

    /** CSV 单元格统一加引号并转义内部引号，避免逗号/换行破坏列结构。 */
    private static String csvCell(String value) {
        String text = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + text + "\"";
    }

    /** 生成结果：本地磁盘文件路径 + 文件流内容（controller 直接回传）。 */
    public record ReportFile(String fileName, Path path, byte[] content) {
    }
}
