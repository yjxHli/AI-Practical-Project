package com.xjy.data.controller;

import com.xjy.data.service.ImportSpecService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T092：导入规范接口契约测试（AC-81 内容断言）。
 * Implements: spec.md#REQ-70、AC-81（v2.24）；plan.md#3.2 /imports/spec、ImportSpecVO。
 */
class ImportSpecControllerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ImportSpecController(new ImportSpecService()))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-81 导入规范：格式与编码=Excel/CSV/JSON")
    void ac81_formatsAndEncoding() throws Exception {
        mockMvc.perform(get("/api/v1/imports/spec"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.supportedFormats",
                        hasItems("Excel（.xlsx）", "CSV（UTF-8）", "JSON")))
                .andExpect(jsonPath("$.data.formatNote").value(containsString("UTF-8")))
                .andExpect(jsonPath("$.data.formatNote").value(containsString("JSON")));
    }

    @Test
    @DisplayName("AC-81 导入规范：必填字段清单 6 项（公司名称/岗位名称/工作城市/行业分类/技能要求/发布日期）")
    void ac81_requiredFields() throws Exception {
        mockMvc.perform(get("/api/v1/imports/spec"))
                .andExpect(jsonPath("$.data.requiredFields.length()").value(6))
                .andExpect(jsonPath("$.data.requiredFields[0]").value("公司名称"))
                .andExpect(jsonPath("$.data.requiredFields[1]").value("岗位名称"))
                .andExpect(jsonPath("$.data.requiredFields[2]").value("工作城市"))
                .andExpect(jsonPath("$.data.requiredFields[3]").value("行业分类"))
                .andExpect(jsonPath("$.data.requiredFields[4]").value("技能要求"))
                .andExpect(jsonPath("$.data.requiredFields[5]").value("发布日期"));
    }

    @Test
    @DisplayName("AC-81 导入规范：标准字段字典 33 项（与导入解析字典一致）")
    void ac81_fieldDictionary() throws Exception {
        mockMvc.perform(get("/api/v1/imports/spec"))
                .andExpect(jsonPath("$.data.fieldDictionary.length()").value(33))
                .andExpect(jsonPath("$.data.fieldDictionary[0].field").value("companyName"))
                .andExpect(jsonPath("$.data.fieldDictionary[0].label").value("公司名称"))
                .andExpect(jsonPath("$.data.fieldDictionary[2].label").value("行业分类"))
                .andExpect(jsonPath("$.data.fieldDictionary[14].field").value("skillRequirement"))
                .andExpect(jsonPath("$.data.fieldDictionary[14].label").value("技能要求"))
                .andExpect(jsonPath("$.data.fieldDictionary[15].field").value("recruitmentReq"))
                .andExpect(jsonPath("$.data.fieldDictionary[15].label").value("招聘需求"))
                .andExpect(jsonPath("$.data.fieldDictionary[32].field").value("companyAddress"))
                .andExpect(jsonPath("$.data.fieldDictionary[32].label").value("公司地址"));
    }

    @Test
    @DisplayName("AC-81 导入规范：行业说明（文件有则用，无则企业匹配/人工确认，仍缺失则校验失败）与技能要求说明（必填映射字段）")
    void ac81_industryAndSkillRules() throws Exception {
        mockMvc.perform(get("/api/v1/imports/spec"))
                .andExpect(jsonPath("$.data.industryRule")
                        .value(allOf(containsString("文件"), containsString("企业"),
                                containsString("人工确认"), containsString("校验失败"))))
                .andExpect(jsonPath("$.data.skillRule")
                        .value(allOf(containsString("必填映射字段"), containsString("AI"),
                                containsString("技能标签"))));
    }

    @Test
    @DisplayName("AC-81 导入规范：数据合规提醒（禁止上传个人联系方式、简历原文等敏感信息）")
    void ac81_complianceReminder() throws Exception {
        mockMvc.perform(get("/api/v1/imports/spec"))
                .andExpect(jsonPath("$.data.compliance")
                        .value(allOf(containsString("个人联系方式"), containsString("简历原文"))));
    }
}
