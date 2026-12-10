package com.xjy.data.service;

import com.alibaba.excel.EasyExcel;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.config.ImportProperties;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.CompanyIndustryCandidateVO;
import com.xjy.data.model.ImportTaskEntity;
import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.ImportTempRecordEntity;
import com.xjy.web.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T062：上传完成后临时任务生成测试（格式校验/标准字段脱敏/批内去重/行业优先与缺省匹配）。
 * Implements: spec.md#REQ-03, REQ-04, AC-04（标准 AC-04）；plan.md#3.2 /imports/upload/complete。
 */
class ImportTaskServiceTest {

    @TempDir
    Path tempDir;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private ImportTaskMapper mapper;
    private ImportProperties properties;
    private ImportTaskService service;

    @BeforeEach
    void setUp() {
        mapper = mock(ImportTaskMapper.class);
        when(mapper.maxDailySequence(any())).thenReturn(0);
        when(mapper.findIndustries(anyList())).thenReturn(List.of());
        when(mapper.insert(any())).thenAnswer(invocation -> {
            ImportTaskEntity task = invocation.getArgument(0);
            task.setId(99L);
            return 1;
        });
        when(mapper.insertTempRecords(anyList())).thenReturn(0);
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
        properties = new ImportProperties();
        service = new ImportTaskService(mapper, new ImportFileParser(), properties, clock);
    }

    @Test
    @DisplayName("AC-04 complete 后生成临时任务：任务编码 IMP-YYYYMMDD-NNN 且状态为待处理")
    void ac04_uploadComplete_createsPendingTaskWithImpCode() throws Exception {
        when(mapper.maxDailySequence("IMP-20261127-")).thenReturn(18);
        Path file = writeUtf8("jobs.csv", """
                公司名称,岗位名称,工作地点,发布日期,薪资,行业
                微步在线,Java开发工程师,南京,2026-11-01,20k-30k,软件和信息技术服务业
                """);

        ImportTaskVO task = service.createFromUpload(file, "jobs.csv", Files.size(file));

        assertThat(task.taskCode()).isEqualTo("IMP-20261127-019");
        assertThat(task.status()).isEqualTo("PENDING");
        assertThat(task.fileName()).isEqualTo("jobs.csv");
        assertThat(task.fileSizeBytes()).isEqualTo(Files.size(file));
        assertThat(task.totalRecords()).isEqualTo(1);

        ArgumentCaptor<ImportTaskEntity> captured = ArgumentCaptor.forClass(ImportTaskEntity.class);
        verify(mapper).insert(captured.capture());
        ImportTaskEntity saved = captured.getValue();
        assertThat(saved.getTaskCode()).isEqualTo("IMP-20261127-019");
        assertThat(saved.getStatus()).isEqualTo("PENDING");
        assertThat(saved.getFileName()).isEqualTo("jobs.csv");
        assertThat(saved.getFileObjectKey()).isEqualTo(file.toString());
        assertThat(saved.getFileSizeBytes()).isEqualTo(Files.size(file));
        assertThat(saved.getSourceChannel()).isEqualTo("人工导入");
        assertThat(saved.getTotalRecords()).isEqualTo(1);
    }

    @Test
    @DisplayName("AC-77 T310 来源表识别：G 表表头写入 source_channel=CnOpenData-G")
    void t310_sourceTableDetectedAndPersisted() throws Exception {
        Path file = writeUtf8("g-table.csv", """
                公司名称,所在省份,所在城市,所在区域,工作地址,岗位,岗位描述,待遇,学历要求,工作年限,福利,发布日期
                示例公司,江苏省,南京,鼓楼区,南京-鼓楼区,Java开发,负责后端开发,15-20K,本科,3-5年,五险一金,2026-11-01
                """);

        service.createFromUpload(file, "g-table.csv", Files.size(file));

        ArgumentCaptor<ImportTaskEntity> captured = ArgumentCaptor.forClass(ImportTaskEntity.class);
        verify(mapper).insert(captured.capture());
        assertThat(captured.getValue().getSourceChannel()).isEqualTo("CnOpenData-G");
    }

    @Test
    @DisplayName("AC-04 支持 .xlsx：按标准字段表头解析并写入临时记录")
    void ac04_xlsxFile_parsedByStandardHeaders() throws Exception {
        Path file = tempDir.resolve("jobs.xlsx");
        List<List<String>> heads = List.of(
                List.of("公司名称"), List.of("岗位名称"), List.of("工作地点"),
                List.of("发布日期"), List.of("薪资"));
        List<List<String>> rows = List.of(
                List.of("游卡", "数据分析师", "杭州", "2026-11-02", "18k-25k"));
        EasyExcel.write(file.toFile()).head(heads).sheet("Sheet1").doWrite(rows);

        ImportTaskVO task = service.createFromUpload(file, "jobs.xlsx", Files.size(file));

        assertThat(task.totalRecords()).isEqualTo(1);
        JsonNode payload = objectMapper.readTree(captureTempRecords().get(0).getRawPayloadJson());
        assertThat(payload.path("companyName").asText()).isEqualTo("游卡");
        assertThat(payload.path("jobName").asText()).isEqualTo("数据分析师");
        assertThat(payload.path("workLocation").asText()).isEqualTo("杭州");
        assertThat(payload.path("publishDate").asText()).isEqualTo("2026-11-02");
    }

    @Test
    @DisplayName("REQ-04 联系电话按 D 表联系人字段入库；邮箱/简历原文等个人信息剔除")
    void ac04_tempRecords_retainContactButDropOtherPii() throws Exception {
        Path file = writeUtf8("jobs.csv", """
                公司名称,岗位名称,工作地点,发布日期,联系电话,邮箱,简历原文,岗位描述
                微步在线,Java开发工程师,南京,2026-11-01,13800000000,hr@example.com,某候选人十年简历,负责后端开发
                """);

        service.createFromUpload(file, "jobs.csv", Files.size(file));

        ImportTempRecordEntity record = captureTempRecords().get(0);
        JsonNode payload = objectMapper.readTree(record.getRawPayloadJson());
        assertThat(payload.fieldNames()).toIterable()
                .containsExactly("companyName", "jobName", "workLocation", "publishDate",
                        "contactPhone", "jd");
        assertThat(payload.path("contactPhone").asText()).isEqualTo("13800000000");
        assertThat(record.getRawPayloadJson()).doesNotContain("hr@example.com", "某候选人十年简历");
        assertThat(record.getValidationStatus()).isEqualTo("PASS");
        assertThat(record.isDiscardFlag()).isFalse();
    }

    @Test
    @DisplayName("AC-04 JSON 格式导入：对象数组解析并生成待处理任务")
    void ac04_jsonFormat_supported() throws Exception {
        Path file = writeUtf8("jobs.json", """
                [{"公司名称":"微步在线","岗位名称":"Java开发工程师","工作城市":"南京",
                  "行业分类":"互联网","技能要求":"Java","发布日期":"2026-11-01"}]
                """);

        ImportTaskVO task = service.createFromUpload(file, "jobs.json", Files.size(file));

        assertThat(task.totalRecords()).isEqualTo(1);
        assertThat(task.status()).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("AC-04 CSV 非 UTF-8 编码显式失败（不按本机编码静默解析）")
    void ac04_nonUtf8Csv_rejectedExplicitly() throws Exception {
        Path file = tempDir.resolve("jobs.csv");
        Files.write(file, "公司名称,岗位名称,工作地点,发布日期\n微步在线,Java开发工程师,南京,2026-11-01"
                .getBytes(Charset.forName("GBK")));

        assertThatThrownBy(() -> service.createFromUpload(file, "jobs.csv", Files.size(file)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("UTF-8");
    }

    @Test
    @DisplayName("AC-04 文件未解析到有效数据行：显式失败（不生成空任务）")
    void ac04_noUsableRows_failsExplicitly() throws Exception {
        Path file = writeUtf8("empty.csv", "姓名,邮箱\n张三,hr@example.com\n");

        assertThatThrownBy(() -> service.createFromUpload(file, "empty.csv", Files.size(file)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("数据行");
    }

    @Test
    @DisplayName("AC-04 按批次去重：岗位名称+公司名称+工作城市重复的行标记废弃")
    void ac04_batchDedupe_marksDuplicateRowDiscarded() throws Exception {
        Path file = writeUtf8("jobs.csv", """
                公司名称,岗位名称,工作地点,发布日期
                微步在线,Java开发工程师,南京,2026-11-01
                微步在线,Java开发工程师,南京,2026-11-01
                游卡,数据分析师,杭州,2026-11-02
                """);

        ImportTaskVO task = service.createFromUpload(file, "jobs.csv", Files.size(file));

        assertThat(task.totalRecords()).isEqualTo(3);
        List<ImportTempRecordEntity> records = captureTempRecords();
        assertThat(records).hasSize(3);
        assertThat(records.get(0).isDiscardFlag()).isFalse();
        assertThat(records.get(1).isDiscardFlag()).isTrue();
        assertThat(records.get(1).getErrorDetail()).contains("重复");
        assertThat(records.get(1).getRowNo()).isEqualTo(3);
        assertThat(records.get(2).isDiscardFlag()).isFalse();
    }

    @Test
    @DisplayName("AC-04 文件已提供行业：直接采用，不查询企业行业")
    void ac04_industryInFile_preferredOverCompany() throws Exception {
        Path file = writeUtf8("jobs.csv", """
                公司名称,岗位名称,工作地点,发布日期,行业
                微步在线,Java开发工程师,南京,2026-11-01,软件和信息技术服务业
                """);

        ImportTaskVO task = service.createFromUpload(file, "jobs.csv", Files.size(file));

        assertThat(task.companyIndustries()).isEmpty();
        verify(mapper, never()).findIndustries(anyList());
    }

    @Test
    @DisplayName("AC-04 文件未提供行业：按公司名称匹配企业行业，未匹配企业列入待确认清单")
    void ac04_missingIndustry_fallsBackToCompanyAndListsPending() throws Exception {
        when(mapper.findIndustries(List.of("微步在线", "游卡")))
                .thenReturn(List.of(new ImportTaskMapper.CompanyIndustry("微步在线", "软件和信息技术服务业")));
        Path file = writeUtf8("jobs.csv", """
                公司名称,岗位名称,工作地点,发布日期
                微步在线,Java开发工程师,南京,2026-11-01
                游卡,数据分析师,杭州,2026-11-02
                """);

        ImportTaskVO task = service.createFromUpload(file, "jobs.csv", Files.size(file));

        assertThat(task.companyIndustries()).containsExactly(
                new CompanyIndustryCandidateVO("微步在线", "软件和信息技术服务业", false),
                new CompanyIndustryCandidateVO("游卡", null, true));
    }

    @Test
    @DisplayName("AC-87 超过分批阈值：只落任务不解析，等待后台分批写入临时表")
    void ac87_largeFile_createsTaskWithoutParsing() throws Exception {
        properties.setLargeFileThreshold(DataSize.ofBytes(1));
        Path file = writeUtf8("big.csv", """
                公司名称,岗位名称,工作地点,发布日期
                微步在线,Java开发工程师,南京,2026-11-01
                """);

        ImportTaskVO task = service.createFromUpload(file, "big.csv", Files.size(file));

        assertThat(task.status()).isEqualTo("PENDING");
        assertThat(task.totalRecords()).isZero();
        assertThat(task.companyIndustries()).isEmpty();
        ArgumentCaptor<ImportTaskEntity> captured = ArgumentCaptor.forClass(ImportTaskEntity.class);
        verify(mapper).insert(captured.capture());
        assertThat(captured.getValue().getBatchStatus()).isEqualTo("PENDING");
        assertThat(captured.getValue().getTotalRecords()).isZero();
        verify(mapper, never()).insertTempRecords(anyList());
        verify(mapper, never()).findIndustries(anyList());
    }

    private Path writeUtf8(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

    @SuppressWarnings("unchecked")
    private List<ImportTempRecordEntity> captureTempRecords() {
        ArgumentCaptor<List<ImportTempRecordEntity>> captured = ArgumentCaptor.forClass(List.class);
        verify(mapper).insertTempRecords(captured.capture());
        return captured.getValue();
    }
}
