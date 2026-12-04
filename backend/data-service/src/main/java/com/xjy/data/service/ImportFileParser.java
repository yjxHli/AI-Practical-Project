package com.xjy.data.service;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.alibaba.excel.exception.ExcelAnalysisStopException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackReader;
import java.io.Reader;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 导入文件流式解析器：逐行回调（CSV 严格 UTF-8 / .xlsx EasyExcel 流式），仅保留标准 32 字段；
 * 另提供映射视图所需的原始表头 + 首行预览（仅读取前两行）。
 * Implements: spec.md#REQ-03、REQ-70；plan.md#4.1 UH-07、#1.4 AD-10（流式分批）。
 */
@Service
public class ImportFileParser {

    /** 标准导入字段字典（A~G 全部来源字段，v2.26/plan v3.45；技能由 AI 从岗位描述抽取，不在此列）。 */
    private static final Map<String, String> STANDARD_FIELDS = standardFields();

    /** 多来源表（A~G）表头别名：来源字段名不统一，统一映射到标准字段（plan v3.22）。 */
    private static final Map<String, String> HEADER_ALIASES = headerAliases();

    /** 描述字段合并优先级：岗位职责 > 职位描述 > 岗位描述 > 职位简述。 */
    private static final Map<String, Integer> DESCRIPTION_PRIORITY = Map.of(
            "岗位职责", 4, "职位描述", 3, "岗位描述", 2, "职位简述", 1);

    /** 标准字段字典对外只读视图（导入规范接口与解析共用同一事实来源）。 */
    public static Map<String, String> standardFieldDictionary() {
        return STANDARD_FIELDS;
    }

    /** 解析出的数据行：rowNo 为文件实际行号（表头为第 1 行）。 */
    public record ParsedRow(int rowNo, Map<String, String> payload) {
    }

    /** 原始表头与首行数据（首行按表头数量补齐空串）。 */
    public record FilePreview(List<String> headers, List<String> firstRow) {
    }

    @FunctionalInterface
    public interface RowHandler {
        void handle(ParsedRow row);
    }

    @FunctionalInterface
    private interface RawRowHandler {
        boolean handle(List<String> cells);
    }

    public void parse(Path file, String fileName, RowHandler handler) {
        if (isJson(fileName)) {
            parseJson(file, handler);
            return;
        }
        int[] rowIndex = {0};
        Map<String, List<ColumnRef>>[] fieldColumns = new Map[]{null};
        forEachRow(file, fileName, cells -> {
            if (rowIndex[0] == 0) {
                fieldColumns[0] = header(cells);
            } else {
                emit(rowIndex[0] + 1, cells, fieldColumns[0], handler);
            }
            rowIndex[0]++;
            return true;
        });
    }

    /** 映射视图预览：流式读取前两行即停止，不扫描全文件。 */
    public FilePreview readPreview(Path file, String fileName) {
        if (isJson(fileName)) {
            return readJsonPreview(file);
        }
        List<List<String>> rows = new ArrayList<>(2);
        forEachRow(file, fileName, cells -> {
            rows.add(cells);
            return rows.size() < 2;
        });
        if (rows.isEmpty()) {
            return new FilePreview(List.of(), List.of());
        }
        List<String> headers = rows.get(0);
        List<String> padded = new ArrayList<>(rows.size() > 1 ? rows.get(1) : List.of());
        while (padded.size() < headers.size()) {
            padded.add("");
        }
        return new FilePreview(headers, padded);
    }

    /** 按原始单元格读取全部行（含首行），供非标准字段导入（如目标企业清单）复用流式解析。 */
    public List<List<String>> readAllRows(Path file, String fileName) {
        if (isJson(fileName)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "目标企业清单仅支持 .xlsx/.csv 文件");
        }
        List<List<String>> rows = new ArrayList<>();
        forEachRow(file, fileName, cells -> {
            rows.add(List.copyOf(cells));
            return true;
        });
        return rows;
    }

    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private static boolean isJson(String fileName) {
        return fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".json");
    }

    /** JSON 流式解析：对象数组或 { "data": [...] }；逐元素读取，避免整文件载入内存。 */
    private void parseJson(Path file, RowHandler handler) {
        try (JsonParser parser = JSON_MAPPER.getFactory().createParser(Files.newInputStream(file))) {
            JsonToken token = parser.nextToken();
            if (token == JsonToken.START_OBJECT) {
                if (!seekDataArray(parser)) {
                    throw new ApiException(ErrorCode.PARAM_INVALID, "JSON 对象需包含 data 数组");
                }
            } else if (token != JsonToken.START_ARRAY) {
                throw new ApiException(ErrorCode.PARAM_INVALID,
                        "JSON 需为对象数组或 { data: [] } 结构");
            }
            int rowNo = 1;
            while (parser.nextToken() != JsonToken.END_ARRAY) {
                JsonNode node = JSON_MAPPER.readTree(parser);
                if (node == null || !node.isObject()) {
                    throw new ApiException(ErrorCode.PARAM_INVALID,
                            "JSON 数组元素必须为对象：第 " + rowNo + " 条");
                }
                Map<String, String> payload = jsonPayload(node);
                if (!payload.values().stream().allMatch(String::isEmpty)) {
                    handler.handle(new ParsedRow(rowNo, payload));
                }
                rowNo++;
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "JSON 文件读取失败：" + ex.getMessage());
        } catch (RuntimeException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "JSON 文件解析失败：" + ex.getMessage());
        }
    }

    private FilePreview readJsonPreview(Path file) {
        try (JsonParser parser = JSON_MAPPER.getFactory().createParser(Files.newInputStream(file))) {
            JsonToken token = parser.nextToken();
            if (token == JsonToken.START_OBJECT) {
                if (!seekDataArray(parser)) {
                    throw new ApiException(ErrorCode.PARAM_INVALID, "JSON 对象需包含 data 数组");
                }
            } else if (token != JsonToken.START_ARRAY) {
                throw new ApiException(ErrorCode.PARAM_INVALID,
                        "JSON 需为对象数组或 { data: [] } 结构");
            }
            JsonToken first = parser.nextToken();
            if (first == null || first == JsonToken.END_ARRAY) {
                return new FilePreview(List.of(), List.of());
            }
            JsonNode node = JSON_MAPPER.readTree(parser);
            if (node == null || !node.isObject()) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "JSON 数组元素必须为对象");
            }
            List<String> headers = new ArrayList<>();
            List<String> firstRow = new ArrayList<>();
            node.fields().forEachRemaining(entry -> {
                headers.add(entry.getKey());
                firstRow.add(jsonText(entry.getValue()));
            });
            return new FilePreview(headers, firstRow);
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "JSON 文件读取失败：" + ex.getMessage());
        }
    }

    /** 从根对象定位 data 数组，返回 true 时解析器停在数组起始 token。 */
    private static boolean seekDataArray(JsonParser parser) throws IOException {
        while (parser.nextToken() == JsonToken.FIELD_NAME) {
            String name = parser.currentName();
            JsonToken value = parser.nextToken();
            if ("data".equals(name) && value == JsonToken.START_ARRAY) {
                return true;
            }
            parser.skipChildren();
        }
        return false;
    }

    private static Map<String, String> jsonPayload(JsonNode node) {
        Map<String, String> payload = new LinkedHashMap<>();
        node.fields().forEachRemaining(entry -> {
            String field = resolveStandardField(entry.getKey());
            if (field == null) {
                return;
            }
            String value = jsonText(entry.getValue()).trim();
            if ("jd".equals(field)) {
                payload.merge("jd", value, (left, right) -> left.isEmpty() ? right
                        : right.isEmpty() ? left : left + "\n" + right);
            } else {
                payload.putIfAbsent(field, value);
            }
        });
        return payload;
    }

    /** JSON 值转文本：数组按逗号合并，避免技能等多值字段丢失。 */
    private static String jsonText(JsonNode value) {
        if (value == null || value.isNull()) {
            return "";
        }
        if (value.isArray()) {
            List<String> parts = new ArrayList<>();
            value.forEach(item -> {
                String text = jsonText(item);
                if (!text.isBlank()) {
                    parts.add(text);
                }
            });
            return String.join(",", parts);
        }
        if (value.isValueNode()) {
            return value.asText("");
        }
        return value.toString();
    }

    private void forEachRow(Path file, String fileName, RawRowHandler handler) {
        if (fileName == null || fileName.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件名不能为空");
        }
        String lowerName = fileName.toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(".csv")) {
            readCsvRows(file, handler);
            return;
        }
        if (lowerName.endsWith(".xlsx")) {
            readXlsxRows(file, handler);
            return;
        }
        throw new ApiException(ErrorCode.PARAM_INVALID,
                "仅支持 .xlsx、.csv（UTF-8）或 .json 格式");
    }

    /** 单遍流式解析：支持逗号分隔、双引号转义与引号内换行。 */
    private void readCsvRows(Path file, RawRowHandler handler) {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try (Reader source = new InputStreamReader(Files.newInputStream(file), decoder)) {
            PushbackReader reader = new PushbackReader(source, 2);
            List<String> row = new ArrayList<>();
            StringBuilder cell = new StringBuilder();
            boolean quoted = false;
            boolean firstChar = true;
            boolean stopped = false;
            int value;
            while (!stopped && (value = reader.read()) != -1) {
                char c = (char) value;
                if (firstChar) {
                    firstChar = false;
                    if (c == '\uFEFF') {
                        continue;
                    }
                }
                if (quoted) {
                    if (c == '"') {
                        int next = reader.read();
                        if (next == '"') {
                            cell.append('"');
                        } else {
                            quoted = false;
                            if (next != -1) {
                                reader.unread(next);
                            }
                        }
                    } else {
                        cell.append(c);
                    }
                    continue;
                }
                if (c == '"') {
                    quoted = true;
                } else if (c == ',') {
                    row.add(cell.toString());
                    cell.setLength(0);
                } else if (c == '\n' || c == '\r') {
                    if (c == '\r') {
                        int next = reader.read();
                        if (next != '\n' && next != -1) {
                            reader.unread(next);
                        }
                    }
                    row.add(cell.toString());
                    cell.setLength(0);
                    stopped = !handler.handle(List.copyOf(row));
                    row.clear();
                } else {
                    cell.append(c);
                }
            }
            if (!stopped && (cell.length() > 0 || !row.isEmpty())) {
                row.add(cell.toString());
                handler.handle(List.copyOf(row));
            }
        } catch (MalformedInputException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "CSV 文件必须为 UTF-8 编码");
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件读取失败：" + ex.getMessage());
        }
    }

    private void readXlsxRows(Path file, RawRowHandler handler) {
        try (InputStream input = Files.newInputStream(file)) {
            EasyExcel.read(input, new AnalysisEventListener<Map<Integer, String>>() {
                        @Override
                        public void invoke(Map<Integer, String> data, AnalysisContext context) {
                            if (!handler.handle(toCells(data))) {
                                throw new ExcelAnalysisStopException();
                            }
                        }

                        @Override
                        public void doAfterAllAnalysed(AnalysisContext context) {
                        }
                    })
                    .sheet(0)
                    .headRowNumber(0)
                    .doRead();
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件读取失败：" + ex.getMessage());
        } catch (RuntimeException ex) {
            if (hasStopSignal(ex)) {
                return;
            }
            if (ex instanceof ApiException apiException) {
                throw apiException;
            }
            throw new ApiException(ErrorCode.PARAM_INVALID, "Excel 文件解析失败：" + ex.getMessage());
        }
    }

    private static boolean hasStopSignal(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current instanceof ExcelAnalysisStopException) {
                return true;
            }
        }
        return false;
    }

    private static List<String> toCells(Map<Integer, String> data) {
        int maxIndex = data.keySet().stream().mapToInt(Integer::intValue).max().orElse(-1);
        List<String> cells = new ArrayList<>(Collections.nCopies(maxIndex + 1, ""));
        data.forEach((index, value) -> cells.set(index, value == null ? "" : value));
        return cells;
    }

    private record ColumnRef(int column, int priority) {
    }

    private static Map<String, List<ColumnRef>> header(List<String> cells) {
        Map<String, List<ColumnRef>> columns = new LinkedHashMap<>();
        for (int column = 0; column < cells.size(); column++) {
            String rawHeader = cells.get(column);
            String field = resolveStandardField(rawHeader);
            if (field != null) {
                String normalized = rawHeader == null ? "" : rawHeader.trim();
                int priority = DESCRIPTION_PRIORITY.getOrDefault(normalized, 0);
                columns.computeIfAbsent(field, key -> new ArrayList<>())
                        .add(new ColumnRef(column, priority));
            }
        }
        return columns;
    }

    private static void emit(int rowNo, List<String> cells,
                             Map<String, List<ColumnRef>> fieldColumns, RowHandler handler) {
        if (fieldColumns == null || fieldColumns.isEmpty()) {
            return;
        }
        Map<String, String> payload = new LinkedHashMap<>();
        fieldColumns.forEach((field, refs) -> {
            String value = "jd".equals(field)
                    ? mergeDescriptions(refs, cells) : cell(cells, refs.get(0).column());
            payload.put(field, value);
        });
        if (payload.values().stream().allMatch(String::isEmpty)) {
            return;
        }
        handler.handle(new ParsedRow(rowNo, payload));
    }

    /** 多个描述列按优先级合并，保留主描述并追加不重复内容（plan v3.22）。 */
    private static String mergeDescriptions(List<ColumnRef> refs, List<String> cells) {
        List<ColumnRef> ordered = refs.stream()
                .sorted(Comparator.comparingInt(ColumnRef::priority).reversed()
                        .thenComparingInt(ColumnRef::column))
                .toList();
        StringBuilder merged = new StringBuilder();
        for (ColumnRef ref : ordered) {
            String value = cell(cells, ref.column());
            if (value.isEmpty() || merged.indexOf(value) >= 0) {
                continue;
            }
            if (merged.length() > 0) {
                merged.append('\n');
            }
            merged.append(value);
        }
        return merged.toString();
    }

    private static String cell(List<String> cells, int column) {
        return column < cells.size() ? cells.get(column).trim() : "";
    }

    /**
     * A~G 来源表头别名解析（仅别名，不含标准字段名）：供映射页预匹配直接复用，命中即视为已映射。
     * Implements: spec.md#REQ-04、AC-77；plan.md#3.2 多来源表导入映射、T311。
     */
    public static String resolveHeaderAlias(String header) {
        if (header == null) {
            return null;
        }
        return HEADER_ALIASES.get(header.trim());
    }

    private static String resolveStandardField(String header) {
        String normalized = header == null ? "" : header.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (isSourceUrlColumn(normalized)) {
            return "sourceUrl";
        }
        String alias = HEADER_ALIASES.get(normalized);
        if (alias != null) {
            return alias;
        }
        for (Map.Entry<String, String> field : STANDARD_FIELDS.entrySet()) {
            if (field.getValue().equals(normalized) || field.getKey().equalsIgnoreCase(normalized)) {
                return field.getKey();
            }
        }
        return null;
    }

    /** 溯源列（原始链接/出处）不进入标准 15 字段字典，但按原文保留供溯源核对（REQ-03/AC-95）。 */
    private static boolean isSourceUrlColumn(String header) {
        return "原始链接".equals(header) || "原始链接或出处".equals(header) || "出处".equals(header)
                || "source_url".equalsIgnoreCase(header) || "sourceUrl".equalsIgnoreCase(header);
    }

    /** A~G 来源表字段别名（覆盖全部来源表头，v2.26/plan v3.45）。 */
    private static Map<String, String> headerAliases() {
        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put("岗位", "jobName");
        aliases.put("公司", "companyName");
        aliases.put("企业名称", "companyName");
        aliases.put("薪资", "salary");
        aliases.put("待遇", "salary");
        aliases.put("工作城市", "workLocation");
        aliases.put("工作地点", "workLocation");
        aliases.put("所在城市", "workLocation");
        aliases.put("城市", "workLocation");
        aliases.put("所属行业", "industry");
        aliases.put("行业", "industry");
        aliases.put("技能要求", "skillRequirement");
        aliases.put("核心技能要求", "skillRequirement");
        aliases.put("能力要求", "skillRequirement");
        aliases.put("工作地点所在区域", "district");
        aliases.put("所在区域", "district");
        aliases.put("工作地址", "workAddress");
        aliases.put("所在省份", "province");
        aliases.put("发布时间", "publishDate");
        aliases.put("时间", "publishDate");
        aliases.put("岗位职责", "jd");
        aliases.put("职位描述", "jd");
        aliases.put("岗位描述", "jd");
        aliases.put("职位简述", "jd");
        aliases.put("学历", "educationRequirement");
        aliases.put("经验", "workExperience");
        aliases.put("工作年限", "workExperience");
        aliases.put("年龄", "ageRequirement");
        aliases.put("招聘人数", "recruitmentReq");
        aliases.put("福利", "benefits");
        aliases.put("相关福利", "benefits");
        aliases.put("公司福利", "benefits");
        aliases.put("福利待遇", "benefits");
        aliases.put("联系人", "contactName");
        aliases.put("联系电话", "contactPhone");
        aliases.put("职位状态", "jobStatus");
        aliases.put("职位标签", "jobTags");
        aliases.put("所属部门", "department");
        aliases.put("下属人数", "subordinateCount");
        aliases.put("关联公司名称", "relatedCompanyName");
        aliases.put("人力资源机构信息", "hrAgencyInfo");
        aliases.put("人力资源机构认证信息", "hrAgencyCert");
        aliases.put("代招关系认证", "agencyRelationCert");
        aliases.put("公司简介", "companyIntro");
        aliases.put("公司规模", "companyScale");
        aliases.put("公司地址", "companyAddress");
        return Collections.unmodifiableMap(aliases);
    }

    private static Map<String, String> standardFields() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("companyName", "公司名称");
        fields.put("jobName", "岗位名称");
        fields.put("industry", "行业分类");
        fields.put("salary", "薪资");
        fields.put("workLocation", "工作城市");
        fields.put("workExperience", "工作年限");
        fields.put("ageRequirement", "年龄要求");
        fields.put("languageRequirement", "语言要求");
        fields.put("jobType", "职位类型");
        fields.put("educationRequirement", "学历要求");
        fields.put("majorRequirement", "专业要求");
        fields.put("genderRequirement", "性别要求");
        fields.put("publishDate", "发布日期");
        fields.put("jd", "岗位描述");
        fields.put("skillRequirement", "技能要求");
        fields.put("recruitmentReq", "招聘需求");
        fields.put("province", "所在省份");
        fields.put("district", "所在区域");
        fields.put("workAddress", "工作地址");
        fields.put("benefits", "福利");
        fields.put("contactName", "联系人");
        fields.put("contactPhone", "联系电话");
        fields.put("jobStatus", "职位状态");
        fields.put("jobTags", "职位标签");
        fields.put("department", "所属部门");
        fields.put("subordinateCount", "下属人数");
        fields.put("relatedCompanyName", "关联公司名称");
        fields.put("hrAgencyInfo", "人力资源机构信息");
        fields.put("hrAgencyCert", "人力资源机构认证信息");
        fields.put("agencyRelationCert", "代招关系认证");
        fields.put("companyIntro", "公司简介");
        fields.put("companyScale", "公司规模");
        fields.put("companyAddress", "公司地址");
        return Collections.unmodifiableMap(fields);
    }
}
