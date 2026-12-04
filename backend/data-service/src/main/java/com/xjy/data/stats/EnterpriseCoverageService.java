package com.xjy.data.stats;

import com.xjy.data.mapper.EnterpriseCoverageMapper;
import com.xjy.data.mapper.TargetCompanyMapper;
import com.xjy.data.model.EnterpriseCoverageVO;
import com.xjy.data.model.TargetCompanyImportResultVO;
import com.xjy.data.model.TargetCompanySummaryVO;
import com.xjy.data.model.TargetCompanyVO;
import com.xjy.data.service.ImportFileParser;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 数据覆盖企业卡与目标企业清单服务。
 * 覆盖率=清单中已有数据企业数÷Excel【软数智云】目标清单总数；清单缺失时显式 null（基准缺失）。
 * 清单维护=全量替换（先清空再写入，单事务；历史版本不留存，v2.22 裁决）。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2、#1.2 GAP-03。
 */
@Service
public class EnterpriseCoverageService {

    private static final String DATA_SCOPE_LABEL = "去重企业主体数";
    private static final int MAX_PAGE_SIZE = 100;

    private final EnterpriseCoverageMapper coverageMapper;
    private final TargetCompanyMapper targetCompanyMapper;
    private final ImportFileParser importFileParser;
    private final Clock clock;

    public EnterpriseCoverageService(EnterpriseCoverageMapper coverageMapper,
                                     TargetCompanyMapper targetCompanyMapper,
                                     ImportFileParser importFileParser, Clock clock) {
        this.coverageMapper = coverageMapper;
        this.targetCompanyMapper = targetCompanyMapper;
        this.importFileParser = importFileParser;
        this.clock = clock;
    }

    public EnterpriseCoverageVO coverage(DashboardFilter filter) {
        StatsCriteria criteria = StatsCriteria.of(
            Scope.TOTAL, filter.periodStart(), filter.periodEnd(), filter);
        long companies = coverageMapper.countDistinctCompanies(criteria);
        long newCompanies = coverageMapper.countNewCompanies(criteria);
        long cities = coverageMapper.countDistinctCities(criteria);
        long targetTotal = targetCompanyMapper.countAll();
        long matched = targetCompanyMapper.countMatchedCompanies();
        Double coveragePercent = targetTotal > 0 ? round(matched * 100.0 / targetTotal) : null;
        return new EnterpriseCoverageVO(companies, newCompanies, cities, targetTotal, matched,
            coveragePercent, DATA_SCOPE_LABEL);
    }

    public TargetCompanySummaryVO targetList(int page, int pageSize) {
        if (page < 1) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "页码必须≥1: " + page);
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                "每页条数必须在 1~" + MAX_PAGE_SIZE + ": " + pageSize);
        }
        long total = targetCompanyMapper.countAll();
        List<TargetCompanyVO> records =
            targetCompanyMapper.selectPage((page - 1) * pageSize, pageSize);
        return new TargetCompanySummaryVO(total, targetCompanyMapper.findLastImportedAt(), records);
    }

    /** 全量替换导入：先清空再写入；文件无有效企业名称时显式拒绝且不破坏现有清单。 */
    @Transactional
    public TargetCompanyImportResultVO importTargetCompanies(
        byte[] content, String fileName, String importedBy) {

        String operator = importedBy == null ? null : importedBy.trim();
        if (operator == null || operator.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "缺少操作人（X-User-Id）");
        }
        if (content == null || content.length == 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "导入文件为空");
        }
        String sourceFile = fileName == null ? "" : fileName.trim();
        if (sourceFile.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件名不能为空");
        }

        List<String> names = parseNames(content, sourceFile);
        if (names.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件未解析到目标企业名称");
        }

        LocalDateTime importedAt = LocalDateTime.now(clock);
        targetCompanyMapper.deleteAll();
        targetCompanyMapper.insertBatch(names, sourceFile, importedAt, operator);
        return new TargetCompanyImportResultVO(names.size(), names.size());
    }

    private List<String> parseNames(byte[] content, String sourceFile) {
        String lowerName = sourceFile.toLowerCase(Locale.ROOT);
        String suffix = lowerName.endsWith(".xlsx") ? ".xlsx" : ".csv";
        Path temp = null;
        try {
            temp = Files.createTempFile("target-company-", suffix);
            Files.write(temp, content);
            return extractNames(importFileParser.readAllRows(temp, sourceFile));
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                "目标企业清单读取失败：" + ex.getMessage());
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // 临时文件清理失败不影响导入结果
                }
            }
        }
    }

    /** 取企业名称列：识别常见表头，无表头时默认首列；同名去重并保留首次出现顺序。 */
    private static List<String> extractNames(List<List<String>> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        int nameColumn = nameColumn(rows.get(0));
        int firstDataRow = nameColumn < 0 ? 0 : 1;
        int column = nameColumn < 0 ? 0 : nameColumn;
        Set<String> names = new LinkedHashSet<>();
        for (int index = firstDataRow; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            String name = column < row.size() ? row.get(column).trim() : "";
            if (!name.isEmpty()) {
                names.add(name);
            }
        }
        return new ArrayList<>(names);
    }

    private static int nameColumn(List<String> header) {
        for (int index = 0; index < header.size(); index++) {
            String value = header.get(index) == null ? "" : header.get(index).trim();
            if (value.equals("企业名称") || value.equals("公司名称") || value.equals("目标企业")
                || value.equalsIgnoreCase("companyName") || value.equalsIgnoreCase("company_name")) {
                return index;
            }
        }
        return -1;
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
