package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.ReportCmd;
import com.xjy.data.model.ReportEntity;
import com.xjy.data.model.ReportVO;
import com.xjy.data.model.WindowVO;
import com.xjy.data.model.WindowVO.ReviewStageVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T242：报告编制测试（AC-32）。
 * RPT-* 编号生成规则、模板生成与上传归档、本地磁盘文件存储、版本与状态口径。
 * Implements: spec.md#REQ-26、AC-32；plan.md#3.2 `/api/v1/reports`。
 */
@DisplayName("ReportService 报告编制（AC-32）")
class ReportServiceTest {

    private ReportMapper reportMapper;
    private AdjustmentWindowService adjustmentWindowService;
    private ReportService service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        reportMapper = mock(ReportMapper.class);
        adjustmentWindowService = mock(AdjustmentWindowService.class);
        when(adjustmentWindowService.window()).thenReturn(completedWindow());
        service = new ReportService(reportMapper, new ReportFileStorage(tempDir.toString()),
                adjustmentWindowService, new ObjectMapper());
    }

    @Test
    @DisplayName("AC-32 模板生成：RPT-日期-当日序号、默认评审中、正文快照落本地磁盘")
    void ac32_createByTemplate() throws Exception {
        when(reportMapper.countByCodePrefix(anyString())).thenReturn(2L);

        ReportVO vo = service.create(new ReportCmd("2026年度人才需求分析报告", "PDF", "BRIEFING",
                "年度人才需求与技能热度分析", "2026年度", 12, "TEMPLATE", "ANNUAL", 2026,
                null, null));

        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        assertThat(vo.reportCode()).isEqualTo("RPT-" + today + "-003");
        assertThat(vo.status()).isEqualTo("REVIEWING");
        assertThat(vo.statusLabel()).isEqualTo("评审中");
        assertThat(vo.versionTag()).isEqualTo("BRIEFING");
        assertThat(vo.versionLabel()).isEqualTo("汇报版");
        assertThat(vo.coverPeriod()).isEqualTo("2026年度");
        assertThat(vo.pageCount()).isEqualTo(12);

        ArgumentCaptor<ReportEntity> captor = ArgumentCaptor.forClass(ReportEntity.class);
        verify(reportMapper).insert(captor.capture());
        ReportEntity saved = captor.getValue();
        assertThat(saved.getReportCode()).isEqualTo(vo.reportCode());
        assertThat(saved.getReportStatus()).isEqualTo("REVIEWING");
        assertThat(saved.getObjectKey())
                .isEqualTo("reports/" + vo.reportCode() + "/" + vo.reportCode() + ".txt");
        assertThat(saved.getFileSize()).isPositive();
        assertThat(saved.getReviewProgressJson())
                .contains("院内初审", "已通过", "校领导审阅", "进行中");

        Path generated = tempDir.resolve(saved.getObjectKey());
        assertThat(generated).exists();
        assertThat(Files.readString(generated, StandardCharsets.UTF_8))
                .contains("2026年度人才需求分析报告")
                .contains("2026年度")
                .contains("汇报版");
    }

    @Test
    @DisplayName("AC-32 上传归档：附件内容原样落盘、大小与格式一致、版本为脱敏公开版")
    void ac32_createByUpload() throws Exception {
        byte[] content = "季度岗位与技能热度分析报告正文".getBytes(StandardCharsets.UTF_8);
        String base64 = Base64.getEncoder().encodeToString(content);
        when(reportMapper.countByCodePrefix(anyString())).thenReturn(0L);

        ReportVO vo = service.create(new ReportCmd("季度岗位与技能热度分析报告", "EXCEL", "PUBLIC",
                "季度分析", "2026Q3", 8, "UPLOAD", null, null,
                "季度报告.xlsx", base64));

        assertThat(vo.versionLabel()).isEqualTo("脱敏公开版");
        assertThat(vo.fileSize()).isEqualTo((long) content.length);

        ArgumentCaptor<ReportEntity> captor = ArgumentCaptor.forClass(ReportEntity.class);
        verify(reportMapper).insert(captor.capture());
        Path stored = tempDir.resolve(captor.getValue().getObjectKey());
        assertThat(stored).exists();
        assertThat(Files.readAllBytes(stored)).isEqualTo(content);
        assertThat(captor.getValue().getObjectKey()).endsWith("季度报告.xlsx");
        assertThat(captor.getValue().getReviewProgressJson())
                .contains("院内初审", "进行中");
    }

    @Test
    @DisplayName("REQ-26 年度/建议类报告：调整窗口评审未完成时显式 409，不生成报告")
    void req26_annualReportRequiresAdjustmentReviewCompleted() {
        when(adjustmentWindowService.window()).thenReturn(incompleteWindow());

        assertThatThrownBy(() -> service.create(new ReportCmd("年度报告", "PDF", "BRIEFING",
                null, "2026年度", 8, "TEMPLATE", "ANNUAL", 2026, null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        verify(reportMapper, never()).insert(any());
    }

    private static WindowVO completedWindow() {
        return new WindowVO("2026年度专业调整窗口", "2026-09-01", "2026-12-31", "评审完成",
                List.of(
                        new ReviewStageVO(1, "系初审", "已通过", "2026-12-08 14:40:15",
                                "张主任", 0, null, "6"),
                        new ReviewStageVO(2, "课程委员会", "已通过", "2026-12-08 14:40:17",
                                "李教授", 0, null, "6"),
                        new ReviewStageVO(3, "院学术委员会", "已通过", "2026-12-08 14:40:21",
                                "王院长", 0, null, "6"),
                        new ReviewStageVO(4, "校长办公会", "已通过", "2026-12-08 14:40:23",
                                "校长办公室", 0, null, "6")));
    }

    private static WindowVO incompleteWindow() {
        return new WindowVO("2026年度专业调整窗口", "2026-09-01", "2026-12-31", "系初审",
                List.of(new ReviewStageVO(1, "系初审", "进行中", null, "张主任", 0, null, null),
                        new ReviewStageVO(2, "课程委员会", "待评审", null, "李教授", 0, null, null),
                        new ReviewStageVO(3, "院学术委员会", "待评审", null, "王院长", 0, null, null),
                        new ReviewStageVO(4, "校长办公会", "待评审", null, "校长办公室", 0, null, null)));
    }

    @Test
    @DisplayName("AC-32 编制参数非法：缺名称/格式或版本或来源不支持/上传缺文件均显式 400 且不入库")
    void ac32_invalidCommandRejected() {
        assertThatThrownBy(() -> service.create(new ReportCmd(" ", "PDF", "BRIEFING", null, null,
                null, "TEMPLATE", "ANNUAL", 2026, null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.create(new ReportCmd("报告", "WORD", "BRIEFING", null, null,
                null, "TEMPLATE", "ANNUAL", 2026, null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.create(new ReportCmd("报告", "PDF", "OTHER", null, null,
                null, "TEMPLATE", "ANNUAL", 2026, null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.create(new ReportCmd("报告", "PDF", "BRIEFING", null, null,
                null, "UPLOAD", null, null, "报告.pdf", null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(reportMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-32 上传内容 Base64 非法：显式 400，不生成报告")
    void ac32_invalidBase64Rejected() {
        assertThatThrownBy(() -> service.create(new ReportCmd("报告", "PDF", "BRIEFING", null, null,
                null, "UPLOAD", null, null, "报告.pdf", "!!!not-base64!!!")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(reportMapper, never()).insert(any());
    }

    @Test
    @DisplayName("REQ-47 报告编制多选建议：去重后逐条写入关联表")
    void linkSuggestions_deduplicated() {
        when(reportMapper.countByCodePrefix(anyString())).thenReturn(0L);
        when(reportMapper.insert(any())).thenAnswer(invocation -> {
            ReportEntity entity = invocation.getArgument(0);
            entity.setId(88L);
            return 1;
        });
        when(reportMapper.insertSuggestionLink(anyLong(), anyLong())).thenReturn(1);

        service.create(new ReportCmd("年度报告", "PDF", "BRIEFING", null, "2026年度", 8,
                "TEMPLATE", "ANNUAL", 2026, null, null, List.of(3L, 3L, 5L)));

        verify(reportMapper).insertSuggestionLink(88L, 3L);
        verify(reportMapper).insertSuggestionLink(88L, 5L);
        verify(reportMapper, times(2)).insertSuggestionLink(eq(88L), anyLong());
    }

    @Test
    @DisplayName("REQ-47 关联建议不存在：显式 400")
    void linkSuggestions_missingSuggestionRejected() {
        when(reportMapper.countByCodePrefix(anyString())).thenReturn(0L);
        when(reportMapper.insert(any())).thenAnswer(invocation -> {
            ReportEntity entity = invocation.getArgument(0);
            entity.setId(88L);
            return 1;
        });
        when(reportMapper.insertSuggestionLink(88L, 5L)).thenReturn(0);

        assertThatThrownBy(() -> service.create(new ReportCmd("年度报告", "PDF", "BRIEFING",
                null, "2026年度", 8, "TEMPLATE", "ANNUAL", 2026, null, null, List.of(5L))))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }

    @Test
    @DisplayName("AC-32 报告列表：状态筛选下传、id 倒序、统计总数")
    void ac32_listReports() {
        ReportEntity row = new ReportEntity();
        row.setId(7L);
        row.setReportCode("RPT-20261130-001");
        row.setReportName("年度报告");
        row.setFormat("PDF");
        row.setReportStatus("PUBLISHED");
        row.setVersionTag("BRIEFING");
        when(reportMapper.list("PUBLISHED")).thenReturn(List.of(row));

        PageVO<ReportVO> page = service.list("published");

        verify(reportMapper).list("PUBLISHED");
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.records()).hasSize(1);
        assertThat(page.records().get(0).statusLabel()).isEqualTo("已发布");
    }

    @Test
    @DisplayName("AC-60 未指定状态（null/空白）：返回全部报告，不触发 400")
    void ac60_listWithoutStatus() {
        when(reportMapper.list(null)).thenReturn(List.of());

        assertThat(service.list(null).total()).isZero();
        assertThat(service.list("  ").total()).isZero();

        verify(reportMapper, org.mockito.Mockito.times(2)).list(null);
    }

    @Test
    @DisplayName("AC-32 列表状态非法：显式 400")
    void ac32_listInvalidStatusRejected() {
        assertThatThrownBy(() -> service.list("DONE"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(reportMapper, never()).list(any());
    }
}
