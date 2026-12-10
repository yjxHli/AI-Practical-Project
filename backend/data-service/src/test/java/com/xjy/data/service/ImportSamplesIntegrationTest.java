package com.xjy.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.config.ImportProperties;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.ImportTaskEntity;
import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.ImportTempRecordEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T314：A~G 七表导入链路集成回归（服务级）。
 * 使用真实「CnOpenData 线上招聘网站信息数据」七个分页拆出的样例文件，验证：
 * 来源表识别 → 解析入库临时记录 → 核心字段映射；不启动外部中间件。
 * 说明：按项目 E2E 约定（E2E_ENABLED!=1 跳过），本用例为服务级集成回归，不等同于 Playwright E2E。
 * Implements: spec.md#REQ-04、AC-04、AC-77；plan.md#3.2 多来源表导入映射、T314。
 */
@DisplayName("A~G 多来源表导入链路（T314）")
class ImportSamplesIntegrationTest {

    @TempDir
    Path tempDir;

    private ImportTaskMapper mapper;
    private ImportTaskService service;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mapper = mock(ImportTaskMapper.class);
        when(mapper.maxDailySequence(any())).thenReturn(0);
        when(mapper.findIndustries(anyList())).thenReturn(List.of());
        when(mapper.insert(any())).thenAnswer(invocation -> {
            ImportTaskEntity task = invocation.getArgument(0);
            task.setId(100L);
            return 1;
        });
        when(mapper.insertTempRecords(anyList())).thenReturn(0);
        Clock clock = Clock.fixed(Instant.parse("2026-12-01T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
        service = new ImportTaskService(mapper, new ImportFileParser(), new ImportProperties(), clock);
    }

    @ParameterizedTest(name = "{0} 表：导入来源={1}，核心字段可解析")
    @CsvSource({"A, CnOpenData-A", "B, CnOpenData-B", "C, CnOpenData-C", "D, CnOpenData-D",
            "E, CnOpenData-E", "F, CnOpenData-F", "G, CnOpenData-G"})
    @DisplayName("T314 A~G 样例文件导入：来源识别正确、临时记录非空、核心字段映射")
    void importEachSourceTable(String letter, String expectedChannel) throws Exception {
        Path file = tempDir.resolve(letter + ".xlsx");
        try (InputStream in = getClass().getResourceAsStream("/import-samples/" + letter + ".xlsx")) {
            assertThat(in).as("样例文件缺失: %s", letter).isNotNull();
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
        }

        ImportTaskVO task = service.createFromUpload(file, letter + ".xlsx", Files.size(file));

        assertThat(task.totalRecords()).isPositive();
        ArgumentCaptor<ImportTaskEntity> taskCaptor = ArgumentCaptor.forClass(ImportTaskEntity.class);
        verify(mapper).insert(taskCaptor.capture());
        assertThat(taskCaptor.getValue().getSourceChannel()).isEqualTo(expectedChannel);

        List<ImportTempRecordEntity> records = captureRecords();
        assertThat(records).hasSize(task.totalRecords());
        JsonNode first = objectMapper.readTree(records.get(0).getRawPayloadJson());
        assertThat(first.path("companyName").asText()).isNotBlank();
        assertThat(first.path("jobName").asText()).isNotBlank();
        assertThat(first.path("workLocation").asText()).isNotBlank();
        if (!"A".equals(letter)) {
            // A 表样例未提供发布日期；其余表均有发布时间/发布日期，统一映射为 publishDate。
            assertThat(first.path("publishDate").asText()).isNotBlank();
        }
    }

    @SuppressWarnings("unchecked")
    private List<ImportTempRecordEntity> captureRecords() {
        ArgumentCaptor<List<ImportTempRecordEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(mapper).insertTempRecords(captor.capture());
        return captor.getValue();
    }
}
