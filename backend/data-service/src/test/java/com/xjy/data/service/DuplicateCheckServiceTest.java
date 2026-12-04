package com.xjy.data.service;

import com.xjy.data.mapper.JobRecordMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T080：重复判定表格驱动测试（3 字段口径：岗位名称 + 公司名称 + 工作城市）。
 * Implements: spec.md#REQ-05、AC-06、INV-01；plan.md#5.2 ①（spec v2.50.0）。
 */
class DuplicateCheckServiceTest {

    private final JobRecordMapper jobRecordMapper = mock(JobRecordMapper.class);
    private final DuplicateCheckService duplicateCheckService = new DuplicateCheckService(jobRecordMapper);

    /** 既有=库内有效记录，新=本批记录。 */
    static Stream<Arguments> duplicateMatrix() {
        return Stream.of(
                Arguments.of("南京云创", "Java 开发工程师", "南京",
                        "南京云创", "Java 开发工程师", "南京", true),
                Arguments.of("南京云创", "Java 开发工程师", "南京",
                        "南京云创科技", "Java 开发工程师", "南京", false),
                Arguments.of("南京云创", "Java 开发工程师", "南京",
                        "南京云创", "java 开发工程师", "南京", true),
                Arguments.of(null, null, null,
                        "杭州星河", "算法工程师", "杭州", false),
                Arguments.of("南京云创", "Java 开发工程师", "南京",
                        "南京云创", "Java 开发工程师", "苏州", false),
                Arguments.of("南京云创", "Java 开发工程师", "南京",
                        "南京云创", "Java 开发工程师", "南京", true));
    }

    @ParameterizedTest(name = "[{index}] 既有=({0},{1},{2}) 新=({3},{4},{5}) 预期重复={6}")
    @MethodSource("duplicateMatrix")
    @DisplayName("AC-06 重复判定：岗位名称+公司名称+工作城市归一后精确匹配；三字段任一不同不判重")
    void ac06_duplicateMatrix(String existingCompany, String existingJob, String existingCity,
                              String newCompany, String newJob, String newCity,
                              boolean expectedDuplicate) {
        Set<String> batchKeys = new HashSet<>();
        if (existingCompany == null) {
            when(jobRecordMapper.findActiveKeysByCompany(anyString())).thenReturn(List.of());
        } else {
            when(jobRecordMapper.findActiveKeysByCompany(DuplicateCheckService.normalize(newCompany)))
                    .thenReturn(List.of(new JobRecordMapper.ExistingJobKey(
                            existingCompany, existingJob, existingCity)));
        }

        boolean duplicate = duplicateCheckService.checkAndMark(
                newCompany, newJob, newCity, batchKeys);

        assertThat(duplicate).isEqualTo(expectedDuplicate);
        assertThat(batchKeys).containsExactly(
                DuplicateCheckService.normalizeKey(newCompany, newJob, newCity));
    }

    @Test
    @DisplayName("AC-06 批内判重：同批同公司同岗位同城市第 2 条判重，且不再查库")
    void ac06_batchDuplicate_secondRecordMarkedWithoutDbLookup() {
        Set<String> batchKeys = new HashSet<>();
        when(jobRecordMapper.findActiveKeysByCompany(anyString())).thenReturn(List.of());

        assertThat(duplicateCheckService.checkAndMark(
                "南京云创", "Java 开发工程师", "南京", batchKeys)).isFalse();
        assertThat(duplicateCheckService.checkAndMark(
                " 南京云创 ", "JAVA   开发工程师", " 南京 ", batchKeys)).isTrue();
        verify(jobRecordMapper, times(1)).findActiveKeysByCompany("南京云创");
    }

    @Test
    @DisplayName("AC-06 批内不同城市不判重")
    void ac06_batchDifferentCity_notDuplicate() {
        Set<String> batchKeys = new HashSet<>();
        when(jobRecordMapper.findActiveKeysByCompany(anyString())).thenReturn(List.of());

        assertThat(duplicateCheckService.checkAndMark(
                "南京云创", "Java 开发工程师", "南京", batchKeys)).isFalse();
        assertThat(duplicateCheckService.checkAndMark(
                "南京云创", "Java 开发工程师", "苏州", batchKeys)).isFalse();
    }

    @Test
    @DisplayName("AC-06 归一规则：trim + 内部空白折叠 + 小写，库内记录同样归一后比较")
    void ac06_normalizationApplied() {
        assertThat(DuplicateCheckService.normalize("  Java\t\t开发  工程师 "))
                .isEqualTo("java 开发 工程师");
        when(jobRecordMapper.findActiveKeysByCompany("南京云创"))
                .thenReturn(List.of(new JobRecordMapper.ExistingJobKey(
                        " 南京云创 ", "JAVA  开发工程师", " 南京 ")));

        assertThat(duplicateCheckService.checkAndMark(
                "南京云创", "java 开发工程师", "南京", new HashSet<>())).isTrue();
    }

    @Test
    @DisplayName("INV-01 仅与有效记录（duplicate_flag=0）比较：查询按归一后公司名精确下推")
    void inv01_onlyActiveRecordsCompared() {
        when(jobRecordMapper.findActiveKeysByCompany(anyString())).thenReturn(List.of());

        duplicateCheckService.checkAndMark(" 南京云创 ", "Java 开发工程师", "南京", new HashSet<>());

        verify(jobRecordMapper).findActiveKeysByCompany("南京云创");
    }
}
