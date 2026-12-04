package com.xjy.data.service;

import com.xjy.data.model.SearchDocument;
import com.xjy.data.model.SearchHitVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 全局检索：查询 ES 只读索引（岗位/技能/企业），MySQL 仍为权威源。
 * 关键词为空显式 400；索引未就绪或 ES 异常显式 503，不回退伪造结果。
 * Implements: plan.md#3.78.0 AD-13 /api/v1/global/search；spec.md#REQ-40。
 */
@Service
public class GlobalSearchService {

    private static final int MAX_HITS = 15;

    private final ElasticsearchOperations elasticsearchOperations;
    private final SearchIndexService searchIndexService;

    public GlobalSearchService(ElasticsearchOperations elasticsearchOperations,
                               SearchIndexService searchIndexService) {
        this.elasticsearchOperations = elasticsearchOperations;
        this.searchIndexService = searchIndexService;
    }

    public List<SearchHitVO> search(String keyword) {
        String normalized = normalize(keyword);
        if (normalized == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "搜索关键词不能为空");
        }
        if (!searchIndexService.isReady()) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "检索索引尚未就绪，请稍后重试");
        }
        try {
            NativeQuery query = NativeQuery.builder()
                    .withQuery(q -> q.bool(b -> b
                            .should(s -> s.matchPhrase(m -> m.field("title").query(normalized).boost(3.0f)))
                            .should(s -> s.matchPhrase(m -> m.field("subtitle").query(normalized)))
                            .minimumShouldMatch("1")))
                    .withPageable(PageRequest.of(0, MAX_HITS))
                    .build();
            return elasticsearchOperations.search(query, SearchDocument.class).stream()
                    .map(SearchHit::getContent)
                    .map(document -> new SearchHitVO(document.getType(), document.getTitle(),
                            document.getSubtitle()))
                    .toList();
        } catch (RuntimeException error) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "检索服务暂不可用，请稍后重试");
        }
    }

    /** 去除通配符与控制字符后返回有效关键词；无有效字符返回 null。 */
    static String normalize(String keyword) {
        if (keyword == null) {
            return null;
        }
        String cleaned = keyword.replaceAll("[%_\\\\]", "").trim();
        return cleaned.isEmpty() ? null : cleaned;
    }
}
