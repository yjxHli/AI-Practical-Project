package com.xjy.data.service;

import com.xjy.data.mapper.GlobalSearchMapper;
import com.xjy.data.model.SearchDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 全局检索索引刷新测试。
 * Implements: spec.md#REQ-40；plan.md#3.78.0 AD-13（ES 只读索引）。
 */
class SearchIndexServiceTest {

    private final ElasticsearchOperations operations = mock(ElasticsearchOperations.class);
    private final IndexOperations indexOperations = mock(IndexOperations.class);
    private final GlobalSearchMapper mapper = mock(GlobalSearchMapper.class);
    private final SearchIndexService service = new SearchIndexService(operations, mapper);

    @Test
    @DisplayName("REQ-40 刷新索引：删除旧索引、创建 mapping 并写入三类文档")
    void req40_refresh_rebuildsIndex() {
        when(operations.indexOps(SearchDocument.class)).thenReturn(indexOperations);
        when(indexOperations.exists()).thenReturn(true);
        when(mapper.listJobs()).thenReturn(List.of(new GlobalSearchMapper.JobHit("Java 开发工程师", 3)));
        when(mapper.listSkills()).thenReturn(List.of(new GlobalSearchMapper.SkillHit("Java", "技能", "编程语言")));
        when(mapper.listCompanies()).thenReturn(List.of(new GlobalSearchMapper.CompanyHit("云启软件", null)));

        service.refresh();

        verify(indexOperations).delete();
        verify(indexOperations).createWithMapping();
        verify(operations).save(anyIterable());
        assertThat(service.isReady()).isTrue();
    }

    @Test
    @DisplayName("REQ-40 刷新失败：索引标记未就绪，异常不外抛")
    void req40_refreshFailure_marksNotReady() {
        when(operations.indexOps(SearchDocument.class)).thenThrow(new RuntimeException("es down"));

        service.refresh();

        assertThat(service.isReady()).isFalse();
        verify(operations, never()).save(anyIterable());
    }
}
