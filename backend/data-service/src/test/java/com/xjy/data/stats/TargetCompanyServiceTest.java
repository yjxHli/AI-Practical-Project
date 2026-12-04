package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.EnterpriseCoverageMapper;
import com.xjy.data.mapper.TargetCompanyMapper;
import com.xjy.data.model.TargetCompanyImportResultVO;
import com.xjy.data.model.TargetCompanySummaryVO;
import com.xjy.data.model.TargetCompanyVO;
import com.xjy.data.service.ImportFileParser;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/**
 * T164 目标企业清单维护口径测试（AC-72）：Excel/CSV 解析、去重、全量替换（先清空再写入，单事务语义）。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2、v2.22 全量替换裁决。
 */
@DisplayName("EnterpriseCoverageService 目标企业清单（AC-72）")
class TargetCompanyServiceTest {

  private EnterpriseCoverageMapper coverageMapper;
  private TargetCompanyMapper targetCompanyMapper;
  private EnterpriseCoverageService service;

  @BeforeEach
  void setUp() {
    coverageMapper = mock(EnterpriseCoverageMapper.class);
    targetCompanyMapper = mock(TargetCompanyMapper.class);
    service = new EnterpriseCoverageService(coverageMapper, targetCompanyMapper,
        new ImportFileParser(),
        Clock.fixed(Instant.parse("2026-11-29T08:00:00Z"), ZoneId.of("UTC")));
  }

  @Test
  @DisplayName("AC-72 清单导入采用全量替换：先清空再写入，同名去重，历史版本不留存")
  void ac72_importReplacesAllRowsInSinglePass() {
    byte[] csv = "企业名称\nA 公司\nB 公司\nA 公司\n".getBytes(StandardCharsets.UTF_8);
    LocalDateTime importedAt = LocalDateTime.of(2026, 11, 29, 8, 0);

    TargetCompanyImportResultVO result = service.importTargetCompanies(csv, "targets.csv", "42");

    assertThat(result.imported()).isEqualTo(2);
    assertThat(result.total()).isEqualTo(2);
    InOrder order = inOrder(targetCompanyMapper);
    order.verify(targetCompanyMapper).deleteAll();
    order.verify(targetCompanyMapper).insertBatch(
        List.of("A 公司", "B 公司"), "targets.csv", importedAt, "42");
  }

  @Test
  @DisplayName("AC-72 导入文件无有效企业名称：显式拒绝且不清空现有清单")
  void ac72_emptyFileIsRejectedWithoutClearing() {
    byte[] csv = "企业名称\n".getBytes(StandardCharsets.UTF_8);

    assertThatThrownBy(() -> service.importTargetCompanies(csv, "targets.csv", "42"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
    verify(targetCompanyMapper, never()).deleteAll();
  }

  @Test
  @DisplayName("AC-72 缺少操作人：显式拒绝（X-User-Id）")
  void ac72_missingOperatorIsRejected() {
    byte[] csv = "企业名称\nA 公司\n".getBytes(StandardCharsets.UTF_8);

    assertThatThrownBy(() -> service.importTargetCompanies(csv, "targets.csv", " "))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
    verify(targetCompanyMapper, never()).deleteAll();
  }

  @Test
  @DisplayName("AC-72 清单摘要：返回总数、最近导入时间与分页记录")
  void ac72_targetListReturnsSummary() {
    LocalDateTime lastImportedAt = LocalDateTime.of(2026, 11, 20, 10, 0);
    List<TargetCompanyVO> records = List.of(
        new TargetCompanyVO("A 公司", "targets.xlsx", lastImportedAt, "42"));
    when(targetCompanyMapper.countAll()).thenReturn(30L);
    when(targetCompanyMapper.findLastImportedAt()).thenReturn(lastImportedAt);
    when(targetCompanyMapper.selectPage(0, 20)).thenReturn(records);

    TargetCompanySummaryVO summary = service.targetList(1, 20);

    assertThat(summary.total()).isEqualTo(30);
    assertThat(summary.lastImportedAt()).isEqualTo(lastImportedAt);
    assertThat(summary.records()).isEqualTo(records);
  }

  @Test
  @DisplayName("AC-72 清单分页参数非法：显式 400（PARAM_INVALID）")
  void ac72_invalidPageIsRejected() {
    assertThatThrownBy(() -> service.targetList(0, 20))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
    assertThatThrownBy(() -> service.targetList(1, 0))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.PARAM_INVALID);
  }
}
