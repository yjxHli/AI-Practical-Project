package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.mapper.ImportValidateMapper;
import com.xjy.data.mapper.TaggingResultMapper;
import com.xjy.data.model.CompanyRef;
import com.xjy.data.model.JobRecordEntity;
import com.xjy.data.model.JobTagEntity;
import com.xjy.data.quality.QualityRuleExecutor;
import com.xjy.data.stats.DashboardCache;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 校验入库：完整性（必填 6 项）/重复/行业回填一体化检查；通过入正式表，不通过仅留临时表标记废弃（INV-08）；
 * 重复记录仍入正式表并标 duplicate_flag（INV-01 不进统计）；系统级失败整体回滚，不产生部分入库。
 * Implements: spec.md#REQ-05、AC-56、INV-01/INV-08；plan.md#3.2 导入链路（2026-12-04 用户裁决：手动触发、6 必填、3 字段去重）。
 */
@Service
public class ImportValidateService {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(ImportValidateService.class);
    private static final Map<String, String> REQUIRED_FIELDS = requiredFields();
    private static final String STATUS_PENDING = ImportTaskStateMachine.Status.PENDING.name();
    private static final String STATUS_PROCESSED = ImportTaskStateMachine.Status.PROCESSED.name();
    private static final String STATUS_ANALYZING = ImportTaskStateMachine.Status.ANALYZING.name();
    private static final String STATUS_COMPLETED = ImportTaskStateMachine.Status.COMPLETED.name();
    private static final String PASS = "PASS";
    private static final String FAIL = "FAIL";
    /** B 表职位标签导入口径：统一按“技能”、来源 IMPORTED，原文保留。 */
    private static final String IMPORTED_TAG_TYPE = "技能";
    private static final String IMPORTED_TAG_SOURCE = "IMPORTED";
    private static final int TAG_NAME_MAX_LENGTH = 128;
    /** 校验入库分页读取大小（大文件临时记录不整批载入内存）。 */
    private static final int VALIDATE_PAGE_SIZE = 1000;
    private static final String BATCH_COMPLETED = "COMPLETED";
    /** 发布日期：yyyy-MM-dd / yyyy/MM/dd / yyyy年M月d日，允许追加时间部分。 */
    private static final Pattern PUBLISH_DATE_PATTERN =
            Pattern.compile("^\\s*(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})日?");

    private final ImportTaskMapper importTaskMapper;
    private final ImportValidateMapper importValidateMapper;
    private final TaggingResultMapper taggingResultMapper;
    private final DuplicateCheckService duplicateCheckService;
    private final ImportTaskStateMachine importTaskStateMachine;
    private final ImportAuditService importAuditService;
    private final TaggingDispatchService taggingDispatchService;
    private final QualityRuleExecutor qualityRuleExecutor;
    private final DashboardCache dashboardCache;
    private final StandardTagMatcher standardTagMatcher;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ImportValidateService(ImportTaskMapper importTaskMapper,
                                 ImportValidateMapper importValidateMapper,
                                 TaggingResultMapper taggingResultMapper,
                                 DuplicateCheckService duplicateCheckService,
                                 ImportTaskStateMachine importTaskStateMachine,
                                 ImportAuditService importAuditService,
                                 TaggingDispatchService taggingDispatchService,
                                 QualityRuleExecutor qualityRuleExecutor,
                                 DashboardCache dashboardCache,
                                 StandardTagMatcher standardTagMatcher,
                                 ObjectMapper objectMapper,
                                 Clock clock) {
        this.importTaskMapper = importTaskMapper;
        this.importValidateMapper = importValidateMapper;
        this.taggingResultMapper = taggingResultMapper;
        this.duplicateCheckService = duplicateCheckService;
        this.importTaskStateMachine = importTaskStateMachine;
        this.importAuditService = importAuditService;
        this.taggingDispatchService = taggingDispatchService;
        this.qualityRuleExecutor = qualityRuleExecutor;
        this.dashboardCache = dashboardCache;
        this.standardTagMatcher = standardTagMatcher;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /** 「开始数据校验」入口：待处理 → 已处理 → 校验入库（2026-12-04 用户裁决，保存映射不触发）。 */
    @Transactional
    public ValidationStats validate(long taskId) {
        ImportTaskMapper.TaskSummary task = importTaskMapper.findTaskById(taskId);
        if (task == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: " + taskId);
        }
        if (!STATUS_PENDING.equals(task.status())) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "仅待处理任务可开始数据校验，当前状态=" + task.status());
        }
        assertLargeFileReady(taskId);
        importTaskStateMachine.assertTransition(task.status(), STATUS_PROCESSED);
        importTaskMapper.updateStatus(taskId, STATUS_PROCESSED, LocalDateTime.now(clock));
        return validateAndIngest(taskId);
    }

    /**
     * 校验入库统计（本次导入批次口径，ASM-09）：
     * passedRecords=校验通过数（含重复）；validRecords=通过且非重复（与结果页“有效记录数”同口径）。
     */
    public record ValidationStats(int totalRecords, int passedRecords, int validRecords,
                                  int duplicateRecords, int missingFieldRecords,
                                  int discardedRecords) {
    }

    @Transactional
    public ValidationStats validateAndIngest(long taskId) {
        ImportTaskMapper.TaskSummary task = importTaskMapper.findTaskById(taskId);
        if (task == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: " + taskId);
        }
        if (!STATUS_PROCESSED.equals(task.status())) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "仅已处理任务可执行校验入库，当前状态=" + task.status());
        }
        assertLargeFileReady(taskId);
        List<TaggingResultMapper.StdTagRow> loadedTags = taggingResultMapper.listActiveStdTags();
        List<TaggingResultMapper.StdTagRow> stdTags =
                loadedTags == null ? List.of() : loadedTags;
        String sourceChannel = importTaskMapper.findSourceChannel(taskId);
        LocalDateTime collectedAt = LocalDateTime.now(clock);
        Set<String> batchKeys = new HashSet<>();
        Map<String, Long> firstRecordIdByKey = new HashMap<>();
        int valid = 0;
        int duplicates = 0;
        int missingFields = 0;
        int discarded = 0;
        int abnormalValues = 0;
        int normalizedFormats = 0;
        int totalRecords = 0;
        int offset = 0;

        while (true) {
            List<ImportTaskMapper.TempRecordRow> rows =
                    importTaskMapper.listTempRecordPage(taskId, offset, VALIDATE_PAGE_SIZE);
            if (rows.isEmpty()) {
                break;
            }
            for (ImportTaskMapper.TempRecordRow row : rows) {
            Map<String, String> payload = readPayload(row);
            String companyName = value(payload, "companyName");
            String industry = value(payload, "industry");
            CompanyRef company = companyName == null ? null
                    : importValidateMapper.findCompany(companyName);
            if (industry == null && company != null) {
                industry = blankToNull(company.getIndustry());
            }
            String incomplete = missingRequiredFields(payload, industry);
            LocalDate publishDate = null;
            if (incomplete == null) {
                publishDate = parsePublishDate(payload.get("publishDate"));
                if (publishDate == null) {
                    incomplete = "发布日期格式非法：" + payload.get("publishDate");
                }
            }
            if (incomplete != null) {
                importTaskMapper.updateTempRecordValidation(taskId, row.rowNo(), FAIL, true, incomplete);
                missingFields++;
                discarded++;
                continue;
            }
            long companyId = ensureCompany(company, companyName, industry, payload);
            String jobName = value(payload, "jobName");
            String workCity = value(payload, "workLocation");
            String duplicateKey = DuplicateCheckService.normalizeKey(companyName, jobName, workCity);
            boolean duplicate = duplicateCheckService.checkAndMark(companyName, jobName, workCity,
                    batchKeys);
            Long duplicateOfId = null;
            if (duplicate) {
                duplicateOfId = firstRecordIdByKey.get(duplicateKey);
                if (duplicateOfId == null) {
                    duplicateOfId = duplicateCheckService.findActiveCounterpartId(companyName,
                            jobName, workCity);
                }
            }
            JobRecordEntity entity = buildRecord(taskId, companyId, payload, industry, publishDate,
                    duplicate, sourceChannel, collectedAt);
            if (duplicate) {
                entity.setDuplicateOfId(duplicateOfId);
                duplicates++;
            }
            importValidateMapper.insertJobRecord(entity);
            if (entity.getId() == null) {
                throw new IllegalStateException("岗位记录主键回填失败（任务 " + task.taskCode()
                        + " 第 " + row.rowNo() + " 行）");
            }
            firstRecordIdByKey.putIfAbsent(duplicateKey, entity.getId());
            if (duplicate && duplicateOfId != null && duplicateOfId != entity.getId()) {
                // 重复记录复用首条有效记录的标签与打标结果，不再进入 AI 打标队列。
                copyDuplicateTagging(duplicateOfId, entity.getId());
            } else {
                importRawTags(entity.getId(),
                        mergeRawTags(payload.get("skillRequirement"), payload.get("jobTags")),
                        stdTags);
            }
            importTaskMapper.updateTempRecordValidation(taskId, row.rowNo(), PASS, false, null);
            if (isAbnormalSalary(payload.get("salary"))) {
                abnormalValues++;
            }
            String rawPublishDate = payload.getOrDefault("publishDate", "");
            if (rawPublishDate.contains("/") || rawPublishDate.contains("年")
                    || rawPublishDate.contains(" ")) {
                normalizedFormats++;
            }
            valid++;
            }
            totalRecords += rows.size();
            if (rows.size() < VALIDATE_PAGE_SIZE) {
                break;
            }
            offset += rows.size();
        }

        qualityRuleExecutor.execute(task.taskCode(), new QualityRuleExecutor.Counters(
                duplicates, missingFields, abnormalValues, normalizedFormats));

        importTaskStateMachine.assertTransition(task.status(), STATUS_ANALYZING);
        LocalDateTime now = LocalDateTime.now(clock);
        importTaskMapper.updateStatus(taskId, STATUS_ANALYZING, now);
        // Implements: [AC-55] 数据版本（任务编码）记入审计日志，经 audit-log 汇聚 user-service
        importAuditService.recordDataVersion(taskId, task.taskCode(), totalRecords, valid);
        int taggingRecords = valid - duplicates;
        if (taggingRecords > 0) {
            taggingDispatchService.dispatch(taskId, task.taskCode(), totalRecords, taggingRecords);
        } else {
            // 本批无有效记录：无可打标数据，不投递空批次，按状态机直接完成（spec v2.26.1）。
            importTaskStateMachine.assertTransition(STATUS_ANALYZING, STATUS_COMPLETED);
            importTaskMapper.markTaggingCompleted(task.taskCode(), now);
        }
        dashboardCache.invalidate();
        return new ValidationStats(totalRecords, valid, valid - duplicates, duplicates,
                missingFields, discarded);
    }

    /** 大文件分批未完成/失败时禁止校验入库；未启用分批的普通任务直接放行。 */
    private void assertLargeFileReady(long taskId) {
        String batchStatus = importTaskMapper.findBatchStatus(taskId);
        if (batchStatus == null || BATCH_COMPLETED.equals(batchStatus)) {
            return;
        }
        throw new ApiException(ErrorCode.CONFLICT,
                "大文件分批解析未完成（状态=" + batchStatus + "），请等待完成后再校验入库");
    }

    private long ensureCompany(CompanyRef company, String companyName, String industry,
                               Map<String, String> payload) {
        if (company != null) {
            fillCompanyProfile(company.getId(), payload);
            return company.getId();
        }
        CompanyRef created = new CompanyRef();
        created.setCompanyName(companyName);
        created.setIndustry(industry);
        created.setCompanyIntro(value(payload, "companyIntro"));
        created.setCompanyScale(value(payload, "companyScale"));
        created.setCompanyAddress(value(payload, "companyAddress"));
        importValidateMapper.insertCompany(created);
        if (created.getId() == null) {
            throw new IllegalStateException("企业主键回填失败：" + companyName);
        }
        return created.getId();
    }

    /** 已有企业按来源表补全公司简介/规模/地址；SQL 仅填充空列，不覆盖已有非空值。 */
    private void fillCompanyProfile(long companyId, Map<String, String> payload) {
        String intro = value(payload, "companyIntro");
        String scale = value(payload, "companyScale");
        String address = value(payload, "companyAddress");
        if (intro == null && scale == null && address == null) {
            return;
        }
        CompanyRef profile = new CompanyRef();
        profile.setId(companyId);
        profile.setCompanyIntro(intro);
        profile.setCompanyScale(scale);
        profile.setCompanyAddress(address);
        importValidateMapper.updateCompanyProfile(profile);
    }

    /**
     * B 表职位标签导入：按分隔符拆分并原文保留写入 job_tag（tag_type=技能、tag_source=IMPORTED）；
     * 同岗位同标签重复导入幂等跳过；与标准标签同名则建立 MAPPED 映射，否则显式 UNMAPPED。
     * Implements: spec.md#REQ-08、INV-03；plan.md#3.2 多来源表导入映射（B 表）、T312。
     */
    /** 重复记录复用首条有效记录的标签、映射、岗位族与 AI 协同标记。 */
    private void copyDuplicateTagging(long sourceId, long targetId) {
        for (TaggingResultMapper.JobTagCopyRow tag
                : taggingResultMapper.listJobTagsForCopy(sourceId)) {
            JobTagEntity copy = new JobTagEntity(targetId, tag.tagName(), tag.tagType(),
                    tag.tagSource(), tag.evidenceText(), tag.aiSignal());
            taggingResultMapper.insertJobTag(copy);
            if (copy.getId() == null) {
                throw new IllegalStateException("重复记录标签复制失败：targetId=" + targetId);
            }
            for (TaggingResultMapper.TagMappingCopyRow mapping
                    : taggingResultMapper.listTagMappingsForCopy(tag.id())) {
                taggingResultMapper.insertTagMapping(copy.getId(), mapping.stdTagId(),
                        mapping.mapStatus(), mapping.mapMethod());
            }
        }
        taggingResultMapper.copyTaggingFields(sourceId, targetId);
    }

    private void importRawTags(long jobId, String rawTags,
                               List<TaggingResultMapper.StdTagRow> stdTags) {
        if (rawTags == null || rawTags.isBlank()) {
            return;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String part : rawTags.split("[;；,，、\\s]+")) {
            String tagName = part.trim();
            if (tagName.isEmpty() || !seen.add(tagName)) {
                continue;
            }
            if (tagName.length() > TAG_NAME_MAX_LENGTH) {
                log.warn("职位标签超过 {} 字符已跳过：jobId={}, tag={}", TAG_NAME_MAX_LENGTH, jobId,
                        tagName);
                continue;
            }
            if (taggingResultMapper.countImportedTag(jobId, tagName, IMPORTED_TAG_TYPE) > 0) {
                continue;
            }
            JobTagEntity tag = new JobTagEntity(jobId, tagName, IMPORTED_TAG_TYPE, IMPORTED_TAG_SOURCE);
            taggingResultMapper.insertJobTag(tag);
            if (tag.getId() == null) {
                throw new IllegalStateException("导入标签主键未生成：jobId=" + jobId
                        + ", tagName=" + tagName);
            }
            Long stdTagId = taggingResultMapper.findStdTagId(tagName, IMPORTED_TAG_TYPE);
            String mapMethod = "CACHE";
            if (stdTagId == null) {
                StandardTagMatcher.Match match = standardTagMatcher.match(tagName,
                        IMPORTED_TAG_TYPE, stdTags);
                if (match != null) {
                    stdTagId = match.stdTagId();
                    mapMethod = match.method();
                }
            }
            taggingResultMapper.insertImportedTagMapping(tag.getId(), stdTagId,
                    stdTagId == null ? "UNMAPPED" : "MAPPED", mapMethod);
        }
    }

    private JobRecordEntity buildRecord(long taskId, long companyId, Map<String, String> payload,
                                        String industry, LocalDate publishDate, boolean duplicate,
                                        String sourceChannel, LocalDateTime collectedAt) {
        JobRecordEntity entity = new JobRecordEntity();
        entity.setTaskId(taskId);
        entity.setCompanyId(companyId);
        entity.setCompanyName(value(payload, "companyName"));
        entity.setJobName(value(payload, "jobName"));
        String workCity = value(payload, "workLocation");
        entity.setWorkCity(workCity);
        String province = value(payload, "province");
        entity.setProvince(province != null ? province : workCity);
        entity.setDistrict(value(payload, "district"));
        entity.setWorkAddress(value(payload, "workAddress"));
        entity.setIndustryCategory(industry);
        entity.setPublishDate(publishDate);
        entity.setSalaryRaw(value(payload, "salary"));
        entity.setJobText(value(payload, "jd"));
        entity.setSkillRequirement(value(payload, "skillRequirement"));
        entity.setEducationRequirement(value(payload, "educationRequirement"));
        entity.setWorkExperience(value(payload, "workExperience"));
        entity.setAgeRequirement(value(payload, "ageRequirement"));
        entity.setLanguageRequirement(value(payload, "languageRequirement"));
        entity.setJobType(value(payload, "jobType"));
        entity.setMajorRequirement(value(payload, "majorRequirement"));
        entity.setGenderRequirement(value(payload, "genderRequirement"));
        entity.setRecruitmentReq(value(payload, "recruitmentReq"));
        entity.setBenefits(value(payload, "benefits"));
        entity.setContactName(value(payload, "contactName"));
        entity.setContactPhone(value(payload, "contactPhone"));
        entity.setJobStatus(value(payload, "jobStatus"));
        entity.setJobTags(value(payload, "jobTags"));
        entity.setDepartment(value(payload, "department"));
        entity.setSubordinateCount(value(payload, "subordinateCount"));
        entity.setRelatedCompanyName(value(payload, "relatedCompanyName"));
        entity.setHrAgencyInfo(value(payload, "hrAgencyInfo"));
        entity.setHrAgencyCert(value(payload, "hrAgencyCert"));
        entity.setAgencyRelationCert(value(payload, "agencyRelationCert"));
        entity.setDuplicateFlag(duplicate);
        entity.setSourceChannel(sourceChannel);
        entity.setCollectedAt(collectedAt);
        entity.setSourceUrl(value(payload, "sourceUrl"));
        return entity;
    }

    /** 异常薪资：缺失或无数值内容（REQ-06 月薪缺失或非数值）。 */
    private static boolean isAbnormalSalary(String salary) {
        return salary == null || salary.isBlank() || salary.chars().noneMatch(Character::isDigit);
    }

    /** 必填字段（公司名称/岗位名称/工作城市/行业分类/技能要求/发布日期）缺失时返回显式诊断，否则 null。 */
    private static String missingRequiredFields(Map<String, String> payload, String industry) {
        List<String> missing = new ArrayList<>();
        REQUIRED_FIELDS.forEach((field, label) -> {
            if (value(payload, field) == null) {
                missing.add(label);
            }
        });
        if (industry == null) {
            missing.add("行业分类");
        }
        if (missing.isEmpty()) {
            return null;
        }
        return "缺失必填字段：" + String.join("、", missing);
    }

    /** 技能要求与职位标签合并为原始标签来源（技能要求为必填映射字段，2026-12-04 裁决）。 */
    private static String mergeRawTags(String skillRequirement, String jobTags) {
        String skills = blankToNull(skillRequirement);
        String tags = blankToNull(jobTags);
        if (skills == null) {
            return tags;
        }
        return tags == null ? skills : skills + ";" + tags;
    }

    /** 支持 yyyy-MM-dd / yyyy/MM/dd / yyyy年M月d日，忽略时间部分；无法识别返回 null。 */
    private static LocalDate parsePublishDate(String publishDate) {
        if (publishDate == null) {
            return null;
        }
        Matcher matcher = PUBLISH_DATE_PATTERN.matcher(publishDate);
        if (!matcher.find()) {
            return null;
        }
        try {
            return LocalDate.of(Integer.parseInt(matcher.group(1)),
                    Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)));
        } catch (DateTimeException ex) {
            return null;
        }
    }

    private Map<String, String> readPayload(ImportTaskMapper.TempRecordRow row) {
        try {
            return objectMapper.readValue(row.rawPayloadJson(),
                    new TypeReference<LinkedHashMap<String, String>>() {
                    });
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "临时记录第 " + row.rowNo() + " 行载荷解析失败：" + ex.getOriginalMessage());
        }
    }

    private static String value(Map<String, String> payload, String field) {
        return blankToNull(payload.get(field));
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Map<String, String> requiredFields() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("companyName", "公司名称");
        fields.put("jobName", "岗位名称");
        fields.put("workLocation", "工作城市");
        fields.put("skillRequirement", "技能要求");
        fields.put("publishDate", "发布日期");
        return Collections.unmodifiableMap(fields);
    }
}
