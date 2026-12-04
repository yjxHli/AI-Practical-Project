package com.xjy.data.service;

import com.xjy.data.config.ImportProperties;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.MappingRuleVO;
import com.xjy.data.model.MappingViewVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T074：映射视图编排测试（表头/首行预览、缓存优先规则、企业行业匹配结果与待确认企业、404）。
 * Implements: spec.md#REQ-04、AC-05、AC-78；plan.md#3.2 MappingViewVO。
 */
@SuppressWarnings("unchecked")
class MappingViewServiceTest {

    @TempDir
    Path tempDir;

    private final ImportTaskMapper mapper = mock(ImportTaskMapper.class);
    private final AtomicInteger aiInvocations = new AtomicInteger();
    private ImportTaskMapper.TaskSummary task;
    private Path sourceFile;
    private MappingViewService service;

    @BeforeEach
    void setUp() throws IOException {
        sourceFile = tempDir.resolve("jobs.csv");
        Files.writeString(sourceFile, """
                公司名称,岗位名称,工作地点,发布日期
                A公司,Java开发,南京,2026-11-01
                """, StandardCharsets.UTF_8);
        task = new ImportTaskMapper.TaskSummary(1L, "IMP-20261127-001", "jobs.csv",
                sourceFile.toString(), 30L, 1, "PENDING");

        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        FieldMappingService.MappingSuggestionClient aiClient = (headers, firstRow) -> {
            aiInvocations.incrementAndGet();
            return headers.stream()
                    .map(header -> new MappingRuleVO(header, "industry".equals(header) ? "industry" : "unknown",
                            89, "AI", "同义匹配", false))
                    .toList();
        };
        FieldMappingService fieldMappingService =
                new FieldMappingService(redisTemplate, new ImportProperties(), aiClient);
        service = new MappingViewService(mapper, new ImportFileParser(), fieldMappingService);
    }

    @Test
    @DisplayName("AC-78 映射视图：返回表头/首行/预匹配规则，仅文件未提供行业的企业进入待确认列表")
    void ac78_mappingView_withIndustryCandidates() {
        when(mapper.findTaskById(1L)).thenReturn(task);
        when(mapper.findCompanyNamesWithoutIndustry(1L)).thenReturn(List.of("A公司", "B公司"));
        when(mapper.findIndustries(List.of("A公司", "B公司"))).thenReturn(List.of(
                new ImportTaskMapper.CompanyIndustry("A公司", "互联网")));

        MappingViewVO view = service.view(1L);

        assertThat(view.taskCode()).isEqualTo("IMP-20261127-001");
        assertThat(view.fileName()).isEqualTo("jobs.csv");
        assertThat(view.fileSizeBytes()).isEqualTo(30L);
        assertThat(view.totalRecords()).isEqualTo(1);
        assertThat(view.headers()).containsExactly("公司名称", "岗位名称", "工作地点", "发布日期");
        assertThat(view.firstRow()).containsExactly("A公司", "Java开发", "南京", "2026-11-01");
        assertThat(view.rules()).hasSize(4);
        MappingRuleVO companyRule = view.rules().stream()
                .filter(rule -> "公司名称".equals(rule.sourceCol())).findFirst().orElseThrow();
        assertThat(companyRule.source()).isEqualTo("AI");
        assertThat(companyRule.confidence()).isEqualTo(89);
        assertThat(view.companyIndustries()).containsExactly(
                new MappingViewVO.CompanyIndustryView("A公司", "互联网", false),
                new MappingViewVO.CompanyIndustryView("B公司", null, true));
        verify(mapper, never()).insert(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("AC-78 automatch 自动匹配剩余字段：返回同一映射视图并再次执行预映射")
    void ac78_automatch_returnsMappingView() {
        when(mapper.findTaskById(1L)).thenReturn(task);
        when(mapper.findCompanyNamesWithoutIndustry(1L)).thenReturn(List.of());

        MappingViewVO view = service.automatch(1L);

        assertThat(view.rules()).hasSize(4);
        assertThat(view.companyIndustries()).isEmpty();
        assertThat(aiInvocations.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("AC-78 文件全部提供行业时待确认企业列表为空（不查询企业库）")
    void ac78_allIndustriesProvided_noCompanyCandidates() {
        when(mapper.findTaskById(1L)).thenReturn(task);
        when(mapper.findCompanyNamesWithoutIndustry(1L)).thenReturn(List.of());

        assertThat(service.view(1L).companyIndustries()).isEmpty();
        verify(mapper, never()).findIndustries(anyList());
    }

    @Test
    @DisplayName("AC-78 任务不存在或源文件缺失：显式 404，不返回空映射视图")
    void ac78_taskOrFileMissing_notFound() {
        when(mapper.findTaskById(2L)).thenReturn(null);
        assertThatThrownBy(() -> service.view(2L))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));

        when(mapper.findTaskById(3L)).thenReturn(new ImportTaskMapper.TaskSummary(
                3L, "IMP-3", "jobs.csv", tempDir.resolve("missing.csv").toString(), 30L, 1, "PENDING"));
        assertThatThrownBy(() -> service.view(3L))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }
}
