package com.xjy.data.service;

import com.xjy.data.mapper.ImportValidateMapper;
import com.xjy.data.mapper.ManualRecordMapper;
import com.xjy.data.model.CompanyRef;
import com.xjy.data.model.JobRecordEntity;
import com.xjy.data.model.ManualRecordCommand;
import com.xjy.data.model.RecordVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 手工补录：必填校验（公司名称/岗位名称/工作地点/发布日期）+ 来源渠道与原始链接强制；
 * 行业缺省按企业已有行业匹配、匹配不到需人工确认后回写企业；技能要求不落库（由 AI 从岗位描述抽取）；
 * 无导入批次（task_id=NULL，H-17），入库后进入打标链路（REQ-56）。
 * Implements: spec.md#REQ-75、REQ-04/05、AC-93、AC-95（v2.24）；plan.md#3.2 /api/v1/records/manual。
 */
@Service
public class ManualRecordService {

    private static final Map<String, String> REQUIRED_FIELDS = requiredFields();

    private final ImportValidateMapper importValidateMapper;
    private final ManualRecordMapper manualRecordMapper;
    private final TaggingDispatchService taggingDispatchService;
    private final Clock clock;

    public ManualRecordService(ImportValidateMapper importValidateMapper,
                               ManualRecordMapper manualRecordMapper,
                               TaggingDispatchService taggingDispatchService,
                               Clock clock) {
        this.importValidateMapper = importValidateMapper;
        this.manualRecordMapper = manualRecordMapper;
        this.taggingDispatchService = taggingDispatchService;
        this.clock = clock;
    }

    @Transactional
    public RecordVO create(ManualRecordCommand command) {
        String missing = missingRequiredFields(command);
        if (missing != null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, missing);
        }
        if (isBlank(command.sourceChannel())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "手工补录必须填写来源渠道");
        }
        if (isBlank(command.sourceUrl())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "手工补录必须填写原始链接或出处");
        }
        LocalDate publishDate = parsePublishDate(command.publishDate());
        String companyName = command.companyName().trim();
        CompanyRef company = importValidateMapper.findCompany(companyName);
        String industry = resolveIndustry(command.industry(), company);
        long companyId = ensureCompany(company, companyName, command.industry());

        JobRecordEntity entity = buildRecord(companyId, command, publishDate, industry);
        manualRecordMapper.insertManualRecord(entity);
        if (entity.getId() == null) {
            throw new IllegalStateException("手工补录岗位记录主键回填失败：" + companyName);
        }
        taggingDispatchService.dispatchManual(entity.getId(), entity.getSourceChannel());
        return toVO(entity);
    }

    /** 行业优先取人工填写值；缺省按企业已有行业匹配；均无则需人工确认（显式拒绝）。 */
    private String resolveIndustry(String confirmedIndustry, CompanyRef company) {
        if (!isBlank(confirmedIndustry)) {
            return confirmedIndustry.trim();
        }
        if (company != null && !isBlank(company.getIndustry())) {
            return company.getIndustry().trim();
        }
        throw new ApiException(ErrorCode.PARAM_INVALID,
                "行业未匹配企业已有行业，需人工确认行业后补录");
    }

    /** 人工确认的行业回写企业（仅企业缺行业时补写，不覆盖已有行业）。 */
    private long ensureCompany(CompanyRef company, String companyName, String confirmedIndustry) {
        if (company != null) {
            if (isBlank(company.getIndustry()) && !isBlank(confirmedIndustry)) {
                CompanyRef writeBack = new CompanyRef();
                writeBack.setCompanyName(companyName);
                writeBack.setIndustry(confirmedIndustry.trim());
                importValidateMapper.insertCompany(writeBack);
            }
            return company.getId();
        }
        CompanyRef created = new CompanyRef();
        created.setCompanyName(companyName);
        created.setIndustry(trimToNull(confirmedIndustry));
        importValidateMapper.insertCompany(created);
        if (created.getId() == null) {
            throw new IllegalStateException("企业主键回填失败：" + companyName);
        }
        return created.getId();
    }

    private JobRecordEntity buildRecord(long companyId, ManualRecordCommand command,
                                        LocalDate publishDate, String industry) {
        JobRecordEntity entity = new JobRecordEntity();
        entity.setTaskId(null);
        entity.setCompanyId(companyId);
        entity.setCompanyName(command.companyName().trim());
        entity.setJobName(command.jobName().trim());
        String workCity = command.workLocation().trim();
        entity.setWorkCity(workCity);
        entity.setProvince(workCity);
        entity.setIndustryCategory(industry);
        entity.setPublishDate(publishDate);
        entity.setSalaryRaw(trimToNull(command.salary()));
        entity.setJobText(trimToNull(command.jobText()));
        entity.setEducationRequirement(trimToNull(command.educationRequirement()));
        entity.setWorkExperience(trimToNull(command.workExperience()));
        entity.setAgeRequirement(trimToNull(command.ageRequirement()));
        entity.setLanguageRequirement(trimToNull(command.languageRequirement()));
        entity.setJobType(trimToNull(command.jobType()));
        entity.setMajorRequirement(trimToNull(command.majorRequirement()));
        entity.setGenderRequirement(trimToNull(command.genderRequirement()));
        entity.setRecruitmentReq(trimToNull(command.recruitmentReq()));
        entity.setBenefits(trimToNull(command.benefits()));
        entity.setDuplicateFlag(false);
        entity.setSourceChannel(command.sourceChannel().trim());
        entity.setCollectedAt(LocalDateTime.now(clock));
        entity.setSourceUrl(command.sourceUrl().trim());
        return entity;
    }

    private static RecordVO toVO(JobRecordEntity entity) {
        return new RecordVO(entity.getId(), entity.getTaskId(), entity.getCompanyName(),
                entity.getJobName(), entity.getWorkCity(), entity.getPublishDate(),
                entity.getIndustryCategory(), entity.getSourceChannel(), entity.getCollectedAt(),
                entity.getSourceUrl());
    }

    private static String missingRequiredFields(ManualRecordCommand command) {
        List<String> missing = new ArrayList<>();
        REQUIRED_FIELDS.forEach((field, label) -> {
            if (isBlank(fieldValue(command, field))) {
                missing.add(label);
            }
        });
        if (missing.isEmpty()) {
            return null;
        }
        return "缺失必填字段：" + String.join("、", missing);
    }

    private static String fieldValue(ManualRecordCommand command, String field) {
        return switch (field) {
            case "companyName" -> command.companyName();
            case "jobName" -> command.jobName();
            case "workLocation" -> command.workLocation();
            case "publishDate" -> command.publishDate();
            default -> null;
        };
    }

    private static LocalDate parsePublishDate(String publishDate) {
        try {
            return LocalDate.parse(publishDate.trim().replace('/', '-'));
        } catch (DateTimeParseException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "发布日期格式非法：" + publishDate);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private static Map<String, String> requiredFields() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("companyName", "公司名称");
        fields.put("jobName", "岗位名称");
        fields.put("workLocation", "工作地点");
        fields.put("publishDate", "发布日期");
        return Collections.unmodifiableMap(fields);
    }
}
