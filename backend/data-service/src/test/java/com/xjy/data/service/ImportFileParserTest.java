package com.xjy.data.service;

import com.xjy.data.service.ImportFileParser.ParsedRow;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 多来源表（A~G）表头别名解析测试（plan v3.22）。
 * 覆盖岗位/待遇/发布时间/所在城市/联系人等来源表字段名，统一映射到标准导入字段；
 * 描述字段按 岗位职责 > 职位描述 > 岗位描述 > 职位简述 合并。
 * Implements: plan.md#3.2 多来源表导入映射；spec.md#REQ-04、AC-04、AC-77。
 */
class ImportFileParserTest {

    @TempDir
    Path tempDir;

    private final ImportFileParser parser = new ImportFileParser();

    @Test
    @DisplayName("REQ-04 A 表表头别名：岗位/待遇/经验/学历映射到标准字段")
    void aTableAliasesAreMapped() throws IOException {
        Map<String, String> payload = firstPayload("""
                公司名称,行业,工作地点,岗位,职位描述,待遇,经验,学历,发布日期
                南京云创,互联网,南京,Java开发,负责后端服务,15k-20k,3年,本科,2026-11-01
                """, "a.csv");

        assertThat(payload).containsEntry("companyName", "南京云创")
                .containsEntry("industry", "互联网")
                .containsEntry("workLocation", "南京")
                .containsEntry("jobName", "Java开发")
                .containsEntry("jd", "负责后端服务")
                .containsEntry("salary", "15k-20k")
                .containsEntry("workExperience", "3年")
                .containsEntry("educationRequirement", "本科")
                .containsEntry("publishDate", "2026-11-01");
    }

    @Test
    @DisplayName("REQ-04 G/D 表表头别名：所在城市优先、省/区/地址与联系人入库")
    void gAndDTableAliasesAreMapped() throws IOException {
        Map<String, String> payload = firstPayload("""
                公司名称,所在省份,所在城市,所在区域,工作地址,岗位,岗位描述,待遇,学历要求,工作年限,福利,发布日期,联系人,联系电话
                苏州云创,江苏省,苏州,工业园区,星湖街 1 号,测试工程师,负责测试,10k-15k,本科,3年,五险一金,2026/11/02,张老师,13800000000
                """, "g.csv");

        assertThat(payload).containsEntry("province", "江苏省")
                .containsEntry("workLocation", "苏州")
                .containsEntry("district", "工业园区")
                .containsEntry("workAddress", "星湖街 1 号")
                .containsEntry("jobName", "测试工程师")
                .containsEntry("jd", "负责测试")
                .containsEntry("benefits", "五险一金")
                .containsEntry("contactName", "张老师")
                .containsEntry("contactPhone", "13800000000")
                .containsEntry("publishDate", "2026/11/02");
    }

    @Test
    @DisplayName("REQ-04 B 表别名：发布时间/招聘人数/相关福利映射到标准字段")
    void bTableAliasesAreMapped() throws IOException {
        Map<String, String> payload = firstPayload("""
                公司名称,岗位,工作地点,发布时间,招聘人数,相关福利,职位描述
                无锡云创,运维工程师,无锡,2026-11-03,2,餐补,负责运维
                """, "b.csv");

        assertThat(payload).containsEntry("publishDate", "2026-11-03")
                .containsEntry("recruitmentReq", "2")
                .containsEntry("benefits", "餐补")
                .containsEntry("jd", "负责运维");
    }

    @Test
    @DisplayName("REQ-04 描述字段合并优先级：岗位职责 > 职位描述 > 岗位描述 > 职位简述")
    void descriptionColumnsAreMergedByPriority() throws IOException {
        Map<String, String> payload = firstPayload("""
                公司名称,岗位,工作地点,发布日期,职位简述,岗位描述,职位描述,岗位职责
                合肥云创,数据开发,合肥,2026-11-04,简述内容,岗位描述内容,职位描述内容,岗位职责内容
                """, "desc.csv");

        assertThat(payload.get("jd")).isEqualTo("""
                岗位职责内容
                职位描述内容
                岗位描述内容
                简述内容""");
    }

    @Test
    @DisplayName("REQ-04/REQ-70 A~G 全字段支持：公司简介/规模/地址、职位状态/标签、部门、下属人数、关联公司、人力资源机构均入库")
    void allSourceColumnsAreMapped() throws IOException {
        Map<String, String> payload = firstPayload("""
                公司名称,公司简介,公司规模,公司地址,职位状态,职位标签,所属部门,下属人数,关联公司名称,人力资源机构信息,人力资源机构认证信息,代招关系认证,所在省份,工作地点,发布日期
                常州云创,专注软件服务,100人,常州新北区,在招,Java、Spring,研发部,10人,常州云创科技,某人力资源公司,已认证,A类,江苏省,常州,2026-11-05
                """, "all.csv");

        assertThat(payload).containsEntry("companyIntro", "专注软件服务")
                .containsEntry("companyScale", "100人")
                .containsEntry("companyAddress", "常州新北区")
                .containsEntry("jobStatus", "在招")
                .containsEntry("jobTags", "Java、Spring")
                .containsEntry("department", "研发部")
                .containsEntry("subordinateCount", "10人")
                .containsEntry("relatedCompanyName", "常州云创科技")
                .containsEntry("hrAgencyInfo", "某人力资源公司")
                .containsEntry("hrAgencyCert", "已认证")
                .containsEntry("agencyRelationCert", "A类")
                .containsEntry("province", "江苏省");
    }

    @Test
    @DisplayName("REQ-04 来源表列名“时间”按发布日期解析（用户补列常见命名）")
    void timeHeaderMapsToPublishDate() throws IOException {
        Map<String, String> payload = firstPayload("""
                公司名称,岗位,工作地点,时间
                无锡云创,运维工程师,无锡,2026-11-03
                """, "time.csv");

        assertThat(payload).containsEntry("publishDate", "2026-11-03");
    }

    @Test
    @DisplayName("REQ-03 JSON 导入：对象数组与 {data:[]} 结构均可解析，多值技能按逗号合并")
    void jsonFileIsParsed() throws IOException {
        Path arrayFile = tempDir.resolve("jobs.json");
        Files.writeString(arrayFile, """
                [{"公司名称":"南京云创","岗位名称":"Java开发","工作城市":"南京",
                  "行业分类":"互联网","技能要求":["Java","Spring"],"发布日期":"2026-11-01"}]
                """, StandardCharsets.UTF_8);
        List<ParsedRow> arrayRows = new ArrayList<>();
        parser.parse(arrayFile, "jobs.json", arrayRows::add);
        assertThat(arrayRows).hasSize(1);
        assertThat(arrayRows.get(0).payload())
                .containsEntry("companyName", "南京云创")
                .containsEntry("jobName", "Java开发")
                .containsEntry("workLocation", "南京")
                .containsEntry("industry", "互联网")
                .containsEntry("skillRequirement", "Java,Spring")
                .containsEntry("publishDate", "2026-11-01");

        Path wrappedFile = tempDir.resolve("wrapped.json");
        Files.writeString(wrappedFile, """
                {"code":0,"data":[{"公司名称":"苏州云创","岗位名称":"测试工程师",
                  "工作城市":"苏州","行业分类":"互联网","技能要求":"Python","发布日期":"2026-11-02"}]}
                """, StandardCharsets.UTF_8);
        List<ParsedRow> wrappedRows = new ArrayList<>();
        parser.parse(wrappedFile, "wrapped.json", wrappedRows::add);
        assertThat(wrappedRows).hasSize(1);
        assertThat(wrappedRows.get(0).payload())
                .containsEntry("companyName", "苏州云创")
                .containsEntry("skillRequirement", "Python");
    }

    @Test
    @DisplayName("REQ-70 标准字段字典 33 项且覆盖 A~G 全部来源字段")
    void standardDictionaryCoversAllSourceFields() {
        assertThat(ImportFileParser.standardFieldDictionary())
                .hasSize(33)
                .containsEntry("skillRequirement", "技能要求")
                .containsEntry("jobStatus", "职位状态")
                .containsEntry("jobTags", "职位标签")
                .containsEntry("department", "所属部门")
                .containsEntry("subordinateCount", "下属人数")
                .containsEntry("relatedCompanyName", "关联公司名称")
                .containsEntry("hrAgencyInfo", "人力资源机构信息")
                .containsEntry("hrAgencyCert", "人力资源机构认证信息")
                .containsEntry("agencyRelationCert", "代招关系认证")
                .containsEntry("companyIntro", "公司简介")
                .containsEntry("companyScale", "公司规模")
                .containsEntry("companyAddress", "公司地址");
    }

    private Map<String, String> firstPayload(String csv, String fileName) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, csv, StandardCharsets.UTF_8);
        List<ParsedRow> rows = new ArrayList<>();
        parser.parse(file, fileName, rows::add);
        assertThat(rows).hasSize(1);
        return rows.get(0).payload();
    }
}
