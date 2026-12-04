package com.xjy.data.service;

import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.MappingViewVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 字段映射视图编排：任务→源文件预览（表头/首行）→缓存优先预匹配→企业行业匹配结果与待确认企业。
 * 仅"文件未提供行业"的企业进入待确认列表（行业写回由人工确认链路 T077 负责）。
 * Implements: spec.md#REQ-04、AC-05、AC-78；plan.md#3.2 /imports/tasks/{id}/mapping。
 */
@Service
public class MappingViewService {

    private final ImportTaskMapper importTaskMapper;
    private final ImportFileParser importFileParser;
    private final FieldMappingService fieldMappingService;

    public MappingViewService(ImportTaskMapper importTaskMapper, ImportFileParser importFileParser,
                              FieldMappingService fieldMappingService) {
        this.importTaskMapper = importTaskMapper;
        this.importFileParser = importFileParser;
        this.fieldMappingService = fieldMappingService;
    }

    public MappingViewVO view(long taskId) {
        return build(taskId);
    }

    /** 自动匹配剩余字段：同样先取缓存，未缓存字段再次请求 AI 预映射。 */
    public MappingViewVO automatch(long taskId) {
        return build(taskId);
    }

    private MappingViewVO build(long taskId) {
        ImportTaskMapper.TaskSummary task = importTaskMapper.findTaskById(taskId);
        if (task == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: " + taskId);
        }
        if (task.fileObjectKey() == null || !Files.isRegularFile(Path.of(task.fileObjectKey()))) {
            throw new ApiException(ErrorCode.NOT_FOUND, "导入任务源文件不存在，无法展示映射视图: " + taskId);
        }
        ImportFileParser.FilePreview preview =
                importFileParser.readPreview(Path.of(task.fileObjectKey()), task.fileName());
        FieldMappingService.PreMappingResult premap =
                fieldMappingService.premap(preview.headers(), preview.firstRow());
        return new MappingViewVO(task.taskCode(), task.fileName(), task.fileSizeBytes(),
                task.totalRecords(), preview.headers(), preview.firstRow(),
                premap.rules(), resolveCompanyIndustries(taskId));
    }

    private List<MappingViewVO.CompanyIndustryView> resolveCompanyIndustries(long taskId) {
        List<String> companyNames = importTaskMapper.findCompanyNamesWithoutIndustry(taskId).stream()
                .filter(name -> name != null && !name.isBlank())
                .distinct()
                .toList();
        if (companyNames.isEmpty()) {
            return List.of();
        }
        Map<String, String> matched = new HashMap<>();
        for (ImportTaskMapper.CompanyIndustry company : importTaskMapper.findIndustries(companyNames)) {
            if (company.companyName() != null && company.industry() != null
                    && !company.industry().isBlank()) {
                matched.putIfAbsent(company.companyName(), company.industry());
            }
        }
        List<MappingViewVO.CompanyIndustryView> views = new ArrayList<>();
        for (String companyName : companyNames) {
            String industry = matched.get(companyName);
            views.add(new MappingViewVO.CompanyIndustryView(companyName, industry, industry == null));
        }
        return views;
    }
}
