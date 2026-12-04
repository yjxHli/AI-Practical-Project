package com.xjy.data.service;

import com.xjy.data.model.SearchDocument;
import com.xjy.data.model.SearchHitVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 全局检索服务测试（ES 查询与显式失败）。
 * Implements: spec.md#REQ-40；plan.md#3.78.0 AD-13 /api/v1/global/search。
 */
class GlobalSearchServiceTest {

    private final ElasticsearchOperations operations = mock(ElasticsearchOperations.class);
    private final SearchIndexService indexService = mock(SearchIndexService.class);
    private final GlobalSearchService service = new GlobalSearchService(operations, indexService);

    @Test
    @DisplayName("REQ-40 检索：返回 ES 命中的岗位/技能/企业")
    void req40_search_returnsIndexedHits() {
        when(indexService.isReady()).thenReturn(true);
        SearchDocument job = new SearchDocument("JOB:Java 开发工程师", "JOB",
                "Java 开发工程师", "12 个有效岗位");
        SearchHit<SearchDocument> hit = mock(SearchHit.class);
        when(hit.getContent()).thenReturn(job);
        SearchHits<SearchDocument> hits = mock(SearchHits.class);
        when(hits.stream()).thenReturn(Stream.of(hit));
        when(operations.search(any(NativeQuery.class), eq(SearchDocument.class))).thenReturn(hits);

        List<SearchHitVO> result = service.search("Java");

        assertThat(result).containsExactly(
                new SearchHitVO("JOB", "Java 开发工程师", "12 个有效岗位"));
    }

    @Test
    @DisplayName("REQ-40 关键词为空：显式 400，不访问索引")
    void req40_blankKeyword_rejected() {
        assertThatThrownBy(() -> service.search("  "))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verifyNoInteractions(operations, indexService);
    }

    @Test
    @DisplayName("REQ-40 索引未就绪：显式 503，不返回伪造结果")
    void req40_indexNotReady_returns503() {
        when(indexService.isReady()).thenReturn(false);

        assertThatThrownBy(() -> service.search("Java"))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
        verifyNoInteractions(operations);
    }

    @Test
    @DisplayName("REQ-40 ES 查询异常：显式 503")
    void req40_esFailure_returns503() {
        when(indexService.isReady()).thenReturn(true);
        when(operations.search(any(NativeQuery.class), eq(SearchDocument.class)))
                .thenThrow(new RuntimeException("es down"));

        assertThatThrownBy(() -> service.search("Java"))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
    }

    @Test
    @DisplayName("REQ-40 通配符清洗：% _ \\ 不进入查询")
    void req40_wildcards_areStripped() {
        assertThat(GlobalSearchService.normalize(" %Ja_va\\ ")).isEqualTo("Java");
        assertThat(GlobalSearchService.normalize("%_\\")).isNull();
    }
}
