package com.xjy.data.service;

import com.xjy.data.mapper.DataQualityCardMapper;
import com.xjy.data.mapper.DataQualityReportMapper;
import com.xjy.data.model.DataQualityCardVO;
import com.xjy.data.model.RecentImportTaskVO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 数据覆盖与质量卡服务：数据来源仅有导入；覆盖区=导入渠道统计（手工补录按日聚合）；
 * 质量评分=软件相关岗位数÷正式表全部记录数×100%（1 位小数，GAP-04 单指标）。
 * Implements: spec.md#REQ-36、AC-38；plan.md#3.2 `/api/v1/dashboard/data-quality`。
 */
@Service
public class DataQualityCardService {

    static final int RECENT_IMPORT_LIMIT = 5;
    private static final String REPORT_DOWNLOAD_URL = "/api/v1/data/reports/data-quality";
    private static final DateTimeFormatter HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm");

    private final DataQualityReportMapper qualityMapper;
    private final DataQualityCardMapper cardMapper;

    public DataQualityCardService(DataQualityReportMapper qualityMapper,
                                  DataQualityCardMapper cardMapper) {
        this.qualityMapper = qualityMapper;
        this.cardMapper = cardMapper;
    }

    public DataQualityCardVO card() {
        long formalRecords = qualityMapper.countFormalRecords();
        long softwareJobs = qualityMapper.countSoftwareJobs();
        List<RecentImportTaskVO> recentImports = cardMapper.findRecentImports(RECENT_IMPORT_LIMIT);
        return new DataQualityCardVO(
            subtitle(cardMapper.findLatestCollectedAt()),
            channels(),
            formalRecords,
            softwareJobs,
            score(softwareJobs, formalRecords),
            recentImports == null ? List.of() : recentImports,
            REPORT_DOWNLOAD_URL);
    }

    /** 固定 3 类导入渠道：人工导入 / 采集任务 / 手工补录（按日聚合批次）。 */
    private List<DataQualityCardVO.ChannelStat> channels() {
        return List.of(
            new DataQualityCardVO.ChannelStat("人工导入",
                cardMapper.countManualImportBatches(), cardMapper.sumManualImportRecords()),
            new DataQualityCardVO.ChannelStat("采集任务",
                cardMapper.countCollectBatches(), cardMapper.sumCollectRecords()),
            new DataQualityCardVO.ChannelStat("手工补录",
                cardMapper.countManualRecordBatches(), cardMapper.countManualRecords()));
    }

    private static String subtitle(LocalDateTime latestCollectedAt) {
        if (latestCollectedAt == null) {
            return "数据来源：导入 · 暂未导入";
        }
        return "数据来源：导入 · 最近导入 " + HOUR_MINUTE.format(latestCollectedAt);
    }

    /** 质量评分保留 1 位小数；正式表无记录时返回 null（前端显示“无法计算”）。 */
    private static Double score(long softwareJobs, long formalRecords) {
        if (formalRecords <= 0) {
            return null;
        }
        return BigDecimal.valueOf(softwareJobs * 100.0 / formalRecords)
            .setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
