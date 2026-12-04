package com.xjy.data.service;

import com.xjy.data.mapper.JobRecordMapper;
import com.xjy.data.model.JobRecordEntity;
import com.xjy.data.model.RecordUpdateCmd;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据质量管理：记录编辑/删除、重复标记取消与重新标记。
 * 编辑只触碰业务字段（来源/AI 标记不可改）；取消重复标记后该记录重新进入统计（INV-01：统计仅取 duplicate_flag=0）；
 * 重新标记重复必须指向同公司同岗位的先到有效记录（CK-05）；维护操作由网关审计拦截记入操作日志（AC-59）。
 * Implements: spec.md#REQ-57、AC-59、INV-01；plan.md#3.2 /api/v1/data/records/**。
 */
@Service
public class DataQualityService {

    private static final Map<String, String> REQUIRED_FIELDS = requiredFields();

    private final JobRecordMapper jobRecordMapper;

    public DataQualityService(JobRecordMapper jobRecordMapper) {
        this.jobRecordMapper = jobRecordMapper;
    }

    /** 编辑记录：必填字段校验通过后更新业务可编辑字段。 */
    public void update(long id, RecordUpdateCmd command) {
        requirePositiveId(id);
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "编辑内容不能为空");
        }
        String missing = missingRequiredFields(command);
        if (missing != null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, missing);
        }
        LocalDate publishDate = parsePublishDate(command.publishDate());
        if (jobRecordMapper.findQualityRow(id) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "岗位记录不存在: " + id);
        }
        if (jobRecordMapper.updateEditableFields(toEntity(id, command, publishDate)) != 1) {
            throw new ApiException(ErrorCode.CONFLICT, "岗位记录编辑失败: " + id);
        }
    }

    /** 删除记录：记录不存在显式 404，不静默成功。 */
    public void delete(long id) {
        requirePositiveId(id);
        if (jobRecordMapper.findQualityRow(id) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "岗位记录不存在: " + id);
        }
        if (jobRecordMapper.deleteById(id) != 1) {
            throw new ApiException(ErrorCode.CONFLICT, "岗位记录删除失败: " + id);
        }
    }

    /**
     * 维护重复标记：false=取消（重新进入统计）；true=重新标记（须指向同公司同岗位先到有效记录）。
     * 标记状态未变化时幂等返回，不重复写库。
     */
    public void setDuplicate(long id, Boolean duplicate) {
        requirePositiveId(id);
        if (duplicate == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "重复标记 duplicate 不能为空");
        }
        JobRecordMapper.QualityRow row = jobRecordMapper.findQualityRow(id);
        if (row == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "岗位记录不存在: " + id);
        }
        if (duplicate == row.duplicateFlag()) {
            return;
        }
        Long duplicateOfId = duplicate ? requireActiveCounterpart(row) : null;
        if (jobRecordMapper.updateDuplicateFlag(id, duplicate, duplicateOfId) != 1) {
            throw new ApiException(ErrorCode.CONFLICT, "重复标记维护失败: " + id);
        }
    }

    private Long requireActiveCounterpart(JobRecordMapper.QualityRow row) {
        String key = DuplicateCheckService.normalizeKey(
                row.companyName(), row.jobName(), row.workCity());
        return jobRecordMapper
                .findActiveCounterparts(DuplicateCheckService.normalize(row.companyName()), row.id())
                .stream()
                .filter(candidate -> key.equals(DuplicateCheckService.normalizeKey(
                        candidate.companyName(), candidate.jobName(), candidate.workCity())))
                .map(JobRecordMapper.ActiveCounterpart::id)
                .findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.CONFLICT,
                        "不存在同公司同岗位同城市的先到有效记录，无法标记重复: " + row.id()));
    }

    private static JobRecordEntity toEntity(long id, RecordUpdateCmd command, LocalDate publishDate) {
        JobRecordEntity entity = new JobRecordEntity();
        entity.setId(id);
        entity.setCompanyName(command.companyName().trim());
        entity.setJobName(command.jobName().trim());
        String workCity = command.workLocation().trim();
        entity.setWorkCity(workCity);
        entity.setProvince(workCity);
        entity.setIndustryCategory(trimToNull(command.industry()));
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
        return entity;
    }

    private static void requirePositiveId(long id) {
        if (id <= 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "记录主键非法: " + id);
        }
    }

    private static LocalDate parsePublishDate(String publishDate) {
        try {
            return LocalDate.parse(publishDate.trim().replace('/', '-'));
        } catch (DateTimeParseException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "发布日期格式非法：" + publishDate);
        }
    }

    private static String missingRequiredFields(RecordUpdateCmd command) {
        List<String> missing = new ArrayList<>();
        REQUIRED_FIELDS.forEach((field, label) -> {
            if (isBlank(fieldValue(command, field))) {
                missing.add(label);
            }
        });
        return missing.isEmpty() ? null : "缺失必填字段：" + String.join("、", missing);
    }

    private static String fieldValue(RecordUpdateCmd command, String field) {
        return switch (field) {
            case "companyName" -> command.companyName();
            case "jobName" -> command.jobName();
            case "workLocation" -> command.workLocation();
            case "publishDate" -> command.publishDate();
            default -> null;
        };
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
        fields.put("workLocation", "工作城市");
        fields.put("publishDate", "发布日期");
        return Collections.unmodifiableMap(fields);
    }
}
