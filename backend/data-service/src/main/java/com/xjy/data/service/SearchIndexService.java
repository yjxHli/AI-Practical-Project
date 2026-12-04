package com.xjy.data.service;

import com.xjy.data.mapper.GlobalSearchMapper;
import com.xjy.data.model.SearchDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 全局检索 ES 只读索引：启动后与定时全量刷新，数据来源为 MySQL 权威表。
 * 刷新失败显式记录错误，索引未就绪时检索接口返回 503。
 * Implements: plan.md#3.78.0 AD-13 /api/v1/global/search；spec.md#REQ-40。
 */
@Service
public class SearchIndexService {

    private static final Logger log = LoggerFactory.getLogger(SearchIndexService.class);

    private final ElasticsearchOperations elasticsearchOperations;
    private final GlobalSearchMapper globalSearchMapper;
    private final AtomicBoolean syncing = new AtomicBoolean(false);
    private volatile boolean ready = false;

    public SearchIndexService(ElasticsearchOperations elasticsearchOperations,
                              GlobalSearchMapper globalSearchMapper) {
        this.elasticsearchOperations = elasticsearchOperations;
        this.globalSearchMapper = globalSearchMapper;
    }

    public boolean isReady() {
        return ready;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        refresh();
    }

    @Scheduled(fixedDelayString = "${search.index.sync-interval-ms:300000}",
            initialDelayString = "${search.index.sync-initial-delay-ms:60000}")
    public void scheduledRefresh() {
        refresh();
    }

    /** 全量重建索引：删除旧索引 → 按注解创建 mapping → 批量写入。 */
    public void refresh() {
        if (!syncing.compareAndSet(false, true)) {
            return;
        }
        try {
            IndexOperations indexOperations = elasticsearchOperations.indexOps(SearchDocument.class);
            if (indexOperations.exists()) {
                indexOperations.delete();
            }
            indexOperations.createWithMapping();
            List<SearchDocument> documents = loadDocuments();
            if (!documents.isEmpty()) {
                elasticsearchOperations.save(documents);
            }
            ready = true;
            log.info("全局检索索引刷新完成，文档数={}", documents.size());
        } catch (RuntimeException error) {
            ready = false;
            log.error("全局检索索引刷新失败，检索将显式不可用", error);
        } finally {
            syncing.set(false);
        }
    }

    private List<SearchDocument> loadDocuments() {
        List<SearchDocument> documents = new ArrayList<>();
        for (GlobalSearchMapper.JobHit job : globalSearchMapper.listJobs()) {
            documents.add(new SearchDocument("JOB:" + job.title(), SearchDocument.TYPE_JOB,
                    job.title(), job.jobCount() + " 个有效岗位"));
        }
        for (GlobalSearchMapper.SkillHit skill : globalSearchMapper.listSkills()) {
            documents.add(new SearchDocument("SKILL:" + skill.title(), SearchDocument.TYPE_SKILL,
                    skill.title(), joinNonBlank(skill.tagType(), skill.category())));
        }
        for (GlobalSearchMapper.CompanyHit company : globalSearchMapper.listCompanies()) {
            documents.add(new SearchDocument("COMPANY:" + company.title(), SearchDocument.TYPE_COMPANY,
                    company.title(), isBlank(company.industry()) ? "企业" : company.industry()));
        }
        return documents;
    }

    private static String joinNonBlank(String first, String second) {
        if (isBlank(first)) {
            return isBlank(second) ? "" : second;
        }
        if (isBlank(second)) {
            return first;
        }
        return first + " · " + second;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
