package com.xjy.data.service;

import com.xjy.data.model.ImportSpecVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 导入规范：格式与编码、必填字段、标准 33 字段字典、行业说明、技能要求说明与数据合规提醒。
 * Implements: spec.md#REQ-70、AC-81（v2.50.0）；plan.md#3.2 /imports/spec。
 */
@Service
public class ImportSpecService {

    private static final List<String> SUPPORTED_FORMATS = List.of("Excel（.xlsx）", "CSV（UTF-8）", "JSON");
    private static final String FORMAT_NOTE =
            "Excel 使用 .xlsx；CSV 必须使用 UTF-8 编码；JSON 支持对象数组或 { data: [] } 结构";
    private static final List<String> REQUIRED_FIELDS =
            List.of("公司名称", "岗位名称", "工作城市", "行业分类", "技能要求", "发布日期");
    private static final String INDUSTRY_RULE =
            "行业分类：文件已提供则直接采用；未提供时按企业已有行业匹配，匹配不到需在字段映射确认环节"
                    + "人工确认一次并回写企业；回填后仍缺失则校验失败";
    private static final String SKILL_RULE =
            "技能要求：必填映射字段，随文件提供（多值可用分隔符隔开）；导入后由 AI 归一为标准技能标签";
    private static final String COMPLIANCE =
            "数据合规：禁止上传个人联系方式、简历原文等敏感信息，仅导入岗位维度的公开数据";

    public ImportSpecVO spec() {
        List<ImportSpecVO.FieldDict> dictionary = ImportFileParser.standardFieldDictionary().entrySet()
                .stream()
                .map(entry -> new ImportSpecVO.FieldDict(entry.getKey(), entry.getValue()))
                .toList();
        return new ImportSpecVO(SUPPORTED_FORMATS, FORMAT_NOTE, REQUIRED_FIELDS, dictionary,
                INDUSTRY_RULE, SKILL_RULE, COMPLIANCE);
    }
}
