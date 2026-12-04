package com.xjy.data.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.xjy.data.mapper.DataQualityCardMapper;
import com.xjy.data.mapper.DataQualityReportMapper;
import com.xjy.data.model.DataQualityCardVO;
import com.xjy.data.model.RecentImportTaskVO;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T172 数据覆盖与质量卡口径测试（AC-38）。
 * 数据来源仅有导入；覆盖区=人工导入/采集任务/手工补录批次与记录数（手工补录按日聚合批次）；
 * 质量评分=软件相关岗位数÷正式表全部记录数×100%（1 位小数）。
 * Implements: spec.md#REQ-36、AC-38；plan.md#3.2 `/api/v1/dashboard/data-quality`。
 */
@DisplayName("DataQualityCardService 数据覆盖与质量卡（AC-38）")
class DataQualityCardServiceTest {

  private DataQualityReportMapper qualityMapper;
  private DataQualityCardMapper cardMapper;
  private DataQualityCardService service;

  @BeforeEach
  void setUp() {
    qualityMapper = mock(DataQualityReportMapper.class);
    cardMapper = mock(DataQualityCardMapper.class);
    service = new DataQualityCardService(qualityMapper, cardMapper);
  }

  @Test
  @DisplayName("AC-38 导入渠道统计（手工补录按日聚合批次）与质量评分 1 位小数")
  void ac38_channelStatsAndQualityScore() {
    when(qualityMapper.countFormalRecords()).thenReturn(100L);
    when(qualityMapper.countSoftwareJobs()).thenReturn(62L);
    when(cardMapper.countManualImportBatches()).thenReturn(3L);
    when(cardMapper.sumManualImportRecords()).thenReturn(100L);
    when(cardMapper.countCollectBatches()).thenReturn(2L);
    when(cardMapper.sumCollectRecords()).thenReturn(50L);
    when(cardMapper.countManualRecordBatches()).thenReturn(4L);
    when(cardMapper.countManualRecords()).thenReturn(7L);
    when(cardMapper.findLatestCollectedAt()).thenReturn(LocalDateTime.of(2026, 11, 29, 10, 30));
    when(cardMapper.findRecentImports(5)).thenReturn(List.of(
        new RecentImportTaskVO(9L, "jobs.xlsx", "COMPLETED",
            LocalDateTime.of(2026, 11, 29, 10, 0))));

    DataQualityCardVO card = service.card();

    assertThat(card.subtitle()).isEqualTo("数据来源：导入 · 最近导入 10:30");
    assertThat(card.channels()).hasSize(3);
    assertThat(card.channels().get(0).channel()).isEqualTo("人工导入");
    assertThat(card.channels().get(0).batchCount()).isEqualTo(3);
    assertThat(card.channels().get(0).recordCount()).isEqualTo(100);
    assertThat(card.channels().get(1).channel()).isEqualTo("采集任务");
    assertThat(card.channels().get(1).batchCount()).isEqualTo(2);
    assertThat(card.channels().get(1).recordCount()).isEqualTo(50);
    assertThat(card.channels().get(2).channel()).isEqualTo("手工补录");
    assertThat(card.channels().get(2).batchCount()).isEqualTo(4);
    assertThat(card.channels().get(2).recordCount()).isEqualTo(7);
    assertThat(card.formalRecordCount()).isEqualTo(100);
    assertThat(card.softwareJobCount()).isEqualTo(62);
    assertThat(card.qualityScorePercent()).isCloseTo(62.0, within(1e-9));
    assertThat(card.recentImports()).hasSize(1);
    assertThat(card.recentImports().get(0).getFileName()).isEqualTo("jobs.xlsx");
    assertThat(card.qualityReportDownloadUrl()).isEqualTo("/api/v1/data/reports/data-quality");

    verify(cardMapper).findRecentImports(5);
  }

  @Test
  @DisplayName("AC-38 质量评分按 1 位小数四舍五入")
  void ac38_qualityScoreIsRoundedToOneDecimal() {
    when(qualityMapper.countFormalRecords()).thenReturn(3L);
    when(qualityMapper.countSoftwareJobs()).thenReturn(2L);
    when(cardMapper.findRecentImports(5)).thenReturn(List.of());

    DataQualityCardVO card = service.card();

    assertThat(card.qualityScorePercent()).isCloseTo(66.7, within(1e-9));
  }

  @Test
  @DisplayName("AC-38 无正式记录与导入：评分显式无法计算，副标题显式暂无导入")
  void ac38_emptyDataIsExplicit() {
    when(qualityMapper.countFormalRecords()).thenReturn(0L);
    when(qualityMapper.countSoftwareJobs()).thenReturn(0L);
    when(cardMapper.findLatestCollectedAt()).thenReturn(null);
    when(cardMapper.findRecentImports(5)).thenReturn(null);

    DataQualityCardVO card = service.card();

    assertThat(card.qualityScorePercent()).isNull();
    assertThat(card.subtitle()).isEqualTo("数据来源：导入 · 暂未导入");
    assertThat(card.channels()).extracting(DataQualityCardVO.ChannelStat::batchCount)
        .containsOnly(0L);
    assertThat(card.recentImports()).isEmpty();
  }

  @Test
  @DisplayName("AC-38 响应无外部数据源分类与覆盖率百分比字段")
  void ac38_hasNoExternalSourceOrCoverageFields() {
    List<String> components = Arrays.stream(DataQualityCardVO.class.getRecordComponents())
        .map(component -> component.getName())
        .toList();

    assertThat(components).noneMatch(name -> name.toLowerCase().contains("external"));
    assertThat(components).noneMatch(name -> name.toLowerCase().contains("coverage"));
  }
}
