package com.xjy.data.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T310：来源表识别测试（AC-04/AC-77）。
 * 按表头签名识别 A~G 来源表并写入 CnOpenData-X；未知/歧义表头不误判。
 * Implements: spec.md#REQ-04、AC-04、AC-77；plan.md#3.2、T310。
 */
@DisplayName("SourceTableDetector 来源表识别（T310）")
class SourceTableDetectorTest {

    static Stream<Arguments> signatureMatrix() {
        // 与「CnOpenData 线上招聘网站信息数据」A~G 分页真实表头一致。
        return Stream.of(
                Arguments.of("A", List.of("公司名称", "公司简介", "公司规模", "公司地址", "行业",
                        "工作地点", "岗位", "职位状态", "职位描述", "待遇", "经验", "学历")),
                Arguments.of("B", List.of("公司名称", "关联公司名称", "公司地址", "工作地点",
                        "工作地点所在区域", "岗位", "职位描述", "职位标签", "所属部门", "相关福利",
                        "招聘人数", "待遇", "语言要求", "发布时间")),
                Arguments.of("C", List.of("公司名称", "关联公司名称", "工作地点", "工作地点所在区域",
                        "岗位", "职位描述", "所属部门", "待遇", "福利", "下属人数", "工作年限",
                        "年龄要求", "语言要求", "职位类型", "学历要求", "专业要求", "性别要求",
                        "发布日期")),
                Arguments.of("D", List.of("公司名称", "关联公司名称", "公司地址", "工作地点", "岗位",
                        "公司福利", "岗位职责", "联系人", "联系电话", "招聘人数", "年龄", "发布时间")),
                Arguments.of("E", List.of("公司名称", "关联公司名称", "工作地点", "工作地点所在区域",
                        "岗位", "职位描述", "待遇", "学历要求", "招聘人数", "发布日期")),
                Arguments.of("F", List.of("公司名称", "关联公司名称", "工作地点", "工作地点所在区域",
                        "工作地址", "岗位", "职位描述", "职位简述", "待遇", "福利待遇", "招聘人数",
                        "发布时间", "人力资源机构信息", "人力资源机构认证信息", "代招关系认证")),
                Arguments.of("G", List.of("公司名称", "所在省份", "所在城市", "所在区域", "工作地址",
                        "岗位", "岗位描述", "待遇", "学历要求", "工作年限", "福利", "发布日期")));
    }

    @ParameterizedTest(name = "{0} 表表头 → CnOpenData-{0}")
    @MethodSource("signatureMatrix")
    @DisplayName("AC-04 按表头签名识别 A~G 来源表")
    void detectSourceTable(String expected, List<String> headers) {
        assertThat(SourceTableDetector.detect(headers)).isEqualTo("CnOpenData-" + expected);
    }

    @Test
    @DisplayName("AC-04 表头首尾空格不影响识别")
    void detectIgnoresWhitespace() {
        assertThat(SourceTableDetector.detect(List.of(" 所在城市 ", " 所在省份 ", " 岗位描述 ")))
                .isEqualTo("CnOpenData-G");
    }

    @Test
    @DisplayName("AC-04 未知表头不误判：返回 null，按人工导入处理")
    void unknownHeadersReturnNull() {
        assertThat(SourceTableDetector.detect(List.of("公司名称", "岗位名称", "工作地点", "发布日期")))
                .isNull();
        assertThat(SourceTableDetector.detect(List.of("任意列A", "任意列B"))).isNull();
    }

    @Test
    @DisplayName("AC-04 仅 1 个特征列或签名并列时返回 null（避免误判）")
    void ambiguousHeadersReturnNull() {
        assertThat(SourceTableDetector.detect(List.of("行业", "岗位名称"))).isNull();
        assertThat(SourceTableDetector.detect(List.of("发布时间", "工作地点所在区域"))).isNull();
    }
}
