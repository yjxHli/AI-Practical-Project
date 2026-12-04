package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.ExportFile;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionExportCmd;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T270：专业调整建议报告导出测试（AC-91）。
 * 建议清单与依据导出 PDF/Excel、内容与页面一致；只读导出无写入口；无建议时显式提示。
 * Implements: spec.md#REQ-73、AC-91；plan.md#3.2 `/api/v1/suggestions/export`。
 */
@DisplayName("SuggestionExportService 专业调整建议报告导出（AC-91）")
class SuggestionExportServiceTest {

    private SuggestionMapper suggestionMapper;
    private ExportRenderer exportRenderer;
    private SuggestionExportService service;

    @BeforeEach
    void setUp() {
        suggestionMapper = mock(SuggestionMapper.class);
        exportRenderer = mock(ExportRenderer.class);
        service = new SuggestionExportService(suggestionMapper,
                new SuggestionItemAssembler(new ObjectMapper()), exportRenderer);
    }

    private static SuggestionEntity suggestion(long id, String code, String type, String status) {
        SuggestionEntity entity = new SuggestionEntity();
        entity.setId(id);
        entity.setSuggestionCode(code);
        entity.setSuggestionType(type);
        entity.setPriority("高");
        entity.setDescription("建议新增知识技能点「大模型应用开发」");
        entity.setDataTagsJson("[\"大模型\",\"应用开发\"]");
        entity.setEvidenceSource("岗位与技能分析-最强技能组合：大模型 + 应用开发");
        entity.setStatus(status);
        entity.setResponsibleOrg("软件学院");
        entity.setImpactScope("软件技术专业");
        entity.setVersion(1);
        return entity;
    }

    @Test
    @DisplayName("AC-91 导出 PDF：建议清单与依据、责任单位、影响范围与页面一致")
    void ac91_exportPdf() {
        when(suggestionMapper.list("COURSE_CONTENT", "PENDING")).thenReturn(List.of(
                suggestion(1L, "ADJ-20261130-001", "COURSE_CONTENT", "PENDING")));
        when(exportRenderer.pdf(anyString(), anyList())).thenReturn(new byte[]{9});

        ExportFile file = service.export(new SuggestionExportCmd(null, "course_content",
                "pending", "pdf"));

        assertThat(file.fileName()).startsWith("suggestions-").endsWith(".pdf");
        assertThat(file.contentType()).isEqualTo(ExportRenderer.PDF_CONTENT_TYPE);
        ArgumentCaptor<String> titleCaptor = ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> linesCaptor = ArgumentCaptor.forClass(List.class);
        verify(exportRenderer).pdf(titleCaptor.capture(), linesCaptor.capture());
        assertThat(titleCaptor.getValue()).isEqualTo("专业调整建议报告");
        assertThat(linesCaptor.getValue())
                .contains("1. ADJ-20261130-001（课程内容·优先级 高）")
                .contains("建议描述：建议新增知识技能点「大模型应用开发」")
                .contains("数据标签：大模型、应用开发")
                .contains("依据：岗位与技能分析-最强技能组合：大模型 + 应用开发")
                .contains("状态：待确认；责任单位：软件学院；影响范围：软件技术专业");
    }

    @Test
    @DisplayName("AC-91 导出 Excel：列含类型/状态/责任单位/影响范围与依据")
    void ac91_exportExcel() {
        when(suggestionMapper.list(null, null)).thenReturn(List.of(
                suggestion(2L, "ADJ-20261130-002", "SKILL_POINT", "CONFIRMED")));
        when(exportRenderer.excel(anyString(), anyList(), anyList())).thenReturn(new byte[]{8});

        ExportFile file = service.export(new SuggestionExportCmd(null, null, null, "excel"));

        assertThat(file.fileName()).startsWith("suggestions-").endsWith(".xlsx");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<List<String>>> rowsCaptor = ArgumentCaptor.forClass(List.class);
        verify(exportRenderer).excel(eq("建议清单"), eq(List.of("建议编号", "类型", "优先级",
                "建议描述", "数据标签", "依据", "状态", "责任单位", "影响范围")), rowsCaptor.capture());
        assertThat(rowsCaptor.getValue()).containsExactly(List.of("ADJ-20261130-002", "知识技能点",
                "高", "建议新增知识技能点「大模型应用开发」", "大模型、应用开发",
                "岗位与技能分析-最强技能组合：大模型 + 应用开发", "已确认", "软件学院",
                "软件技术专业"));
    }

    @Test
    @DisplayName("AC-91 无建议：显式提示且不生成空文件")
    void ac91_emptyRejected() {
        when(suggestionMapper.list("DIRECTION", null)).thenReturn(List.of());

        assertThatThrownBy(() -> service.export(new SuggestionExportCmd(null, "DIRECTION",
                null, "pdf")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(exportRenderer, never()).pdf(anyString(), anyList());
    }

    @Test
    @DisplayName("AC-91 只读导出：仅查询建议，不产生任何写操作（无修改入口）")
    void ac91_readOnlyNoWrites() {
        when(suggestionMapper.list(null, null)).thenReturn(List.of(
                suggestion(1L, "ADJ-20261130-001", "COURSE_CONTENT", "PENDING")));
        when(exportRenderer.pdf(anyString(), anyList())).thenReturn(new byte[]{1});

        service.export(new SuggestionExportCmd(null, null, null, "pdf"));

        verify(suggestionMapper, never()).insert(any());
        verify(suggestionMapper, never()).adopt(anyLong(), anyInt());
        verify(suggestionMapper, never()).countByCodePrefix(anyString());
    }

    @Test
    @DisplayName("AC-91 参数非法（类型/状态/格式/报告关联）：显式 400")
    void ac91_invalidRequest() {
        assertThatThrownBy(() -> service.export(new SuggestionExportCmd(null, "UNKNOWN",
                null, "pdf")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.export(new SuggestionExportCmd(null, null,
                "DONE", "pdf")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.export(new SuggestionExportCmd(null, null,
                null, "word")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.export(new SuggestionExportCmd(10L, null,
                null, "pdf")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }
}
