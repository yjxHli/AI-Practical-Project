package com.xjy.data.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.data.model.TargetCompanyImportResultVO;
import com.xjy.data.model.TargetCompanySummaryVO;
import com.xjy.data.model.TargetCompanyVO;
import com.xjy.data.stats.EnterpriseCoverageService;
import com.xjy.web.GlobalExceptionHandler;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * T164 目标企业清单维护 API 契约测试（AC-72）：清单摘要（总数/最近导入时间/示例）与 Excel/CSV 导入。
 * 全量替换与解析口径由 TargetCompanyServiceTest 覆盖；本测试只验证控制器装配与响应字段。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2 `/api/v1/dashboard/enterprise-coverage/target-list`。
 */
@DisplayName("目标企业清单 API（REQ-31/AC-72）")
class TargetCompanyControllerTest {

  private EnterpriseCoverageService enterpriseCoverageService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    enterpriseCoverageService = mock(EnterpriseCoverageService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(
            new TargetCompanyController(enterpriseCoverageService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-72 清单摘要：返回清单总数、最近导入时间与分页记录（覆盖率分母核对）")
  void ac72_targetListReturnsSummaryAndRecords() throws Exception {
    when(enterpriseCoverageService.targetList(2, 5)).thenReturn(new TargetCompanySummaryVO(
        30,
        LocalDateTime.of(2026, 11, 20, 10, 0),
        List.of(new TargetCompanyVO("A 公司", "targets.xlsx",
            LocalDateTime.of(2026, 11, 20, 10, 0), "42"))));

    mockMvc.perform(get("/api/v1/dashboard/enterprise-coverage/target-list")
            .param("page", "2")
            .param("pageSize", "5"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(30))
        .andExpect(jsonPath("$.data.lastImportedAt").exists())
        .andExpect(jsonPath("$.data.records.length()").value(1))
        .andExpect(jsonPath("$.data.records[0].companyName").value("A 公司"))
        .andExpect(jsonPath("$.data.records[0].sourceFile").value("targets.xlsx"));
  }

  @Test
  @DisplayName("AC-72 导入目标企业清单：返回导入条数与替换后清单总数")
  void ac72_importReplacesTargetList() throws Exception {
    when(enterpriseCoverageService.importTargetCompanies(any(byte[].class), eq("targets.csv"),
        eq("42"))).thenReturn(new TargetCompanyImportResultVO(2, 2));
    MockMultipartFile file = new MockMultipartFile(
        "file", "targets.csv", "text/csv", "企业名称\nA 公司\nB 公司".getBytes());

    mockMvc.perform(multipart("/api/v1/dashboard/enterprise-coverage/target-list/import")
            .file(file)
            .header("X-User-Id", "42"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.imported").value(2))
        .andExpect(jsonPath("$.data.total").value(2));

    verify(enterpriseCoverageService).importTargetCompanies(any(byte[].class), eq("targets.csv"),
        eq("42"));
  }
}
