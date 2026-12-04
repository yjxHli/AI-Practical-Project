package com.xjy.data.service;

import com.xjy.data.model.DashboardExportCmd;
import com.xjy.data.model.ExportFile;
import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.StatsCalculator.ChangeRate;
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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * T268：看板统计报告导出测试（AC-90）。
 * 按当前筛选条件导出 PDF/Excel，数值与看板口径一致（INV-06），无数据显式提示不生成空文件。
 * Implements: spec.md#REQ-73、AC-90；plan.md#3.2 `/api/v1/dashboard/export`。
 */
@DisplayName("DashboardExportService 看板统计报告导出（AC-90）")
class DashboardExportServiceTest {

    private DashboardService dashboardService;
    private ExportRenderer exportRenderer;
    private DashboardExportService service;

    @BeforeEach
    void setUp() {
        dashboardService = mock(DashboardService.class);
        exportRenderer = mock(ExportRenderer.class);
        service = new DashboardExportService(dashboardService, exportRenderer);
    }

    private static JobDemandCardVO card(long total) {
        return new JobDemandCardVO(total, ChangeRate.computable(12.5),
                ChangeRate.notComputable(), List.of(new JobDemandCardVO.TrendPoint("07-01", 10)),
                "去重职位数");
    }

    @Test
    @DisplayName("AC-90 导出 PDF：筛选条件与岗位需求统计卡数值与看板口径一致")
    void ac90_exportPdfWithDashboardNumbers() {
        when(dashboardService.jobDemand(any())).thenReturn(card(123));
        when(exportRenderer.pdf(anyString(), anyList())).thenReturn(new byte[]{1, 2, 3});

        ExportFile file = service.export(new DashboardExportCmd("QUARTER", "2026Q3",
                "江苏省", "互联网", "SOFTWARE_RD", "pdf"));

        assertThat(file.fileName()).isEqualTo("dashboard-2026Q3.pdf");
        assertThat(file.contentType()).isEqualTo(ExportRenderer.PDF_CONTENT_TYPE);
        assertThat(file.content()).containsExactly(1, 2, 3);

        ArgumentCaptor<DashboardFilter> filterCaptor = ArgumentCaptor.forClass(DashboardFilter.class);
        verify(dashboardService).jobDemand(filterCaptor.capture());
        assertThat(filterCaptor.getValue().periodValue()).isEqualTo("2026Q3");
        assertThat(filterCaptor.getValue().region()).isEqualTo("江苏省");
        assertThat(filterCaptor.getValue().jobFamily()).isEqualTo("SOFTWARE_RD");

        ArgumentCaptor<String> titleCaptor = ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> linesCaptor = ArgumentCaptor.forClass(List.class);
        verify(exportRenderer).pdf(titleCaptor.capture(), linesCaptor.capture());
        assertThat(titleCaptor.getValue()).contains("看板统计报告").contains("2026Q3");
        assertThat(linesCaptor.getValue())
                .contains("统计周期：2026Q3")
                .contains("区域：江苏省")
                .contains("行业：互联网")
                .contains("岗位族：软件研发")
                .contains("岗位需求总量（去重）：123")
                .contains("同比：12.5%")
                .contains("环比：不可计算")
                .contains("数据口径：去重职位数");
    }

    @Test
    @DisplayName("AC-90 导出 Excel：筛选与统计值写入建议表格")
    void ac90_exportExcel() {
        when(dashboardService.jobDemand(any())).thenReturn(card(88));
        when(exportRenderer.excel(anyString(), anyList(), anyList())).thenReturn(new byte[]{4});

        ExportFile file = service.export(new DashboardExportCmd("YEAR", "2026",
                null, null, null, "excel"));

        assertThat(file.fileName()).isEqualTo("dashboard-2026.xlsx");
        assertThat(file.contentType()).isEqualTo(ExportRenderer.EXCEL_CONTENT_TYPE);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<List<String>>> rowsCaptor = ArgumentCaptor.forClass(List.class);
        verify(exportRenderer).excel(org.mockito.ArgumentMatchers.eq("看板统计报告"),
                org.mockito.ArgumentMatchers.eq(List.of("统计项", "数值")), rowsCaptor.capture());
        assertThat(rowsCaptor.getValue())
                .contains(List.of("区域", "长三角全域"),
                        List.of("行业", "全部行业"),
                        List.of("岗位族", "全部岗位族"),
                        List.of("岗位需求总量（去重）", "88"));
    }

    @Test
    @DisplayName("AC-90 当前筛选无数据：显式提示且不生成空文件")
    void ac90_noDataRejected() {
        when(dashboardService.jobDemand(any())).thenReturn(card(0));

        assertThatThrownBy(() -> service.export(new DashboardExportCmd("QUARTER", "2026Q3",
                "江苏省", null, null, "pdf")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(exportRenderer, never()).pdf(anyString(), anyList());
    }

    @Test
    @DisplayName("AC-90 筛选/格式非法：显式 400，不查询统计")
    void ac90_invalidRequestRejected() {
        assertThatThrownBy(() -> service.export(new DashboardExportCmd("QUARTER", "2026Q9",
                null, null, null, "pdf")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.export(new DashboardExportCmd("QUARTER", "2026Q3",
                null, null, null, "ppt")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verifyNoInteractions(dashboardService);
    }
}
