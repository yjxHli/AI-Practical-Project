package com.xjy.curriculum.service;

import com.xjy.curriculum.client.IndustryTagClient;
import com.xjy.curriculum.mapper.TagSyncMapper;
import com.xjy.curriculum.model.TagSyncEntity;
import com.xjy.curriculum.model.TagSyncOptionVO;
import com.xjy.curriculum.model.TagSyncResultVO;
import com.xjy.curriculum.model.TagSyncSource;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 同步技能标签：将岗位侧去重标签写入 tag_sync(tag_kind=INDUSTRY)，
 * 并将标准技能目录写入 tag_sync(tag_kind=STD, source_tag_ref=std_skill_tag.id)，
 * 供知识技能点关联与知识图谱覆盖率使用。重复同步按 (tag_kind, source_tag_ref) 更新不新增（UQ-13）。
 * 同步源不可用时显式失败，不写入部分数据（UH-17/INV-07）。
 * Implements: spec.md#REQ-53、REQ-07、AC-53；plan.md#3.2 `/course-updates/tag-sync`；db-design.md#TABLE-35。
 */
@Service
public class IndustryTagSyncService {

    public static final String KIND_INDUSTRY = "INDUSTRY";
    public static final String KIND_STD = "STD";

    private final TagSyncMapper tagSyncMapper;
    private final IndustryTagClient industryTagClient;
    private final Clock clock;

    public IndustryTagSyncService(TagSyncMapper tagSyncMapper, IndustryTagClient industryTagClient,
                                  Clock clock) {
        this.tagSyncMapper = tagSyncMapper;
        this.industryTagClient = industryTagClient;
        this.clock = clock;
    }

    @Transactional
    public TagSyncResultVO sync() {
        TagSyncSource source = industryTagClient.fetch();
        if (source == null || source.industryTags() == null) {
            throw new IllegalStateException(
                    "产业技能标签同步源不可用：data-service 未返回标签清单");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        int synced = 0;
        Set<String> seen = new HashSet<>();
        for (TagSyncSource.IndustryTag tag : source.industryTags()) {
            validate(tag);
            if (!seen.add(tag.sourceTagRef())) {
                continue;
            }
            TagSyncEntity existing = tagSyncMapper.findByKindAndRef(KIND_INDUSTRY,
                    tag.sourceTagRef());
            if (existing == null) {
                TagSyncEntity entity = new TagSyncEntity();
                entity.setTagKind(KIND_INDUSTRY);
                entity.setSourceTagRef(tag.sourceTagRef());
                entity.setTagName(tag.tagName());
                entity.setTagType(tag.tagType());
                entity.setSyncedAt(now);
                tagSyncMapper.insert(entity);
            } else {
                existing.setTagName(tag.tagName());
                existing.setTagType(tag.tagType());
                existing.setSyncedAt(now);
                tagSyncMapper.update(existing);
            }
            synced++;
        }
        List<TagSyncSource.StdTag> stdTags = source.stdTags() == null
                ? List.of() : source.stdTags();
        for (TagSyncSource.StdTag tag : stdTags) {
            validateStd(tag);
            String ref = String.valueOf(tag.id());
            TagSyncEntity existing = tagSyncMapper.findByKindAndRef(KIND_STD, ref);
            if (existing == null) {
                TagSyncEntity entity = new TagSyncEntity();
                entity.setTagKind(KIND_STD);
                entity.setSourceTagRef(ref);
                entity.setTagCode(tag.tagCode());
                entity.setTagName(tag.tagName());
                entity.setTagType(tag.tagType());
                entity.setSyncedAt(now);
                tagSyncMapper.insert(entity);
            } else {
                existing.setTagCode(tag.tagCode());
                existing.setTagName(tag.tagName());
                existing.setTagType(tag.tagType());
                existing.setSyncedAt(now);
                tagSyncMapper.update(existing);
            }
            synced++;
        }
        return new TagSyncResultVO(synced, source.industryTags().size() + stdTags.size());
    }

    /** 课程侧已同步标签候选集（默认 INDUSTRY，供技能点关联选择）。 */
    public List<TagSyncOptionVO> listOptions(String kind) {
        String normalized = kind == null || kind.isBlank() ? KIND_INDUSTRY
                : kind.trim().toUpperCase(Locale.ROOT);
        if (!KIND_INDUSTRY.equals(normalized) && !KIND_STD.equals(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "标签类型仅支持 INDUSTRY/STD：" + kind);
        }
        return tagSyncMapper.listByKind(normalized).stream()
                .map(tag -> new TagSyncOptionVO(tag.getId(), tag.getSourceTagRef(),
                        tag.getTagName(), tag.getTagType()))
                .toList();
    }

    private static void validateStd(TagSyncSource.StdTag tag) {
        if (tag == null || tag.id() <= 0) {
            throw new IllegalStateException("标准技能标签缺少有效 ID");
        }
        if (tag.tagName() == null || tag.tagName().isBlank()) {
            throw new IllegalStateException("标准技能标签缺少标签名称：id=" + tag.id());
        }
        if (tag.tagType() == null || tag.tagType().isBlank()) {
            throw new IllegalStateException("标准技能标签缺少标签类型：id=" + tag.id());
        }
    }

    private static void validate(TagSyncSource.IndustryTag tag) {
        if (tag == null || tag.sourceTagRef() == null || tag.sourceTagRef().isBlank()) {
            throw new IllegalStateException("产业技能标签同步源存在空标签引用");
        }
        if (tag.tagName() == null || tag.tagName().isBlank()) {
            throw new IllegalStateException(
                    "产业技能标签缺少标签名称：" + tag.sourceTagRef());
        }
        if (tag.tagType() == null || tag.tagType().isBlank()) {
            throw new IllegalStateException(
                    "产业技能标签缺少标签类型：" + tag.sourceTagRef());
        }
    }
}
