package com.xjy.data.quality;

import com.xjy.data.mapper.QualityLedgerMapper;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.QualityLedgerVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 质量处理台账：写入问题类型/数据量/处理动作/规则编码快照/处理人/时间；按批次分页查询。
 * Implements: spec.md#REQ-76、AC-94；db-design.md#TABLE-44、LR-08。
 */
@Service
public class QualityLedgerService {

    private static final int MAX_PAGE_SIZE = 100;

    private final QualityLedgerMapper qualityLedgerMapper;
    private final Clock clock;

    public QualityLedgerService(QualityLedgerMapper qualityLedgerMapper, Clock clock) {
        this.qualityLedgerMapper = qualityLedgerMapper;
        this.clock = clock;
    }

    public void record(String importTaskCode, String issueType, int recordCount, String action,
                       String ruleCode, String handledBy) {
        requireText(importTaskCode, "批次编码不能为空");
        requireText(issueType, "问题类型不能为空");
        requireText(action, "处理动作不能为空");
        requireText(handledBy, "处理人不能为空");
        if (recordCount < 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "台账数据量不能为负数：" + recordCount);
        }
        qualityLedgerMapper.insert(new QualityLedgerMapper.LedgerEntry(importTaskCode.trim(),
                issueType.trim(), recordCount, action.trim(), ruleCode, handledBy.trim(),
                LocalDateTime.now(clock)));
    }

    public PageVO<QualityLedgerVO> query(String batchId, int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "分页参数非法：page=" + page + "，pageSize=" + pageSize);
        }
        String batch = batchId == null || batchId.isBlank() ? null : batchId.trim();
        long total = qualityLedgerMapper.countByBatch(batch);
        List<QualityLedgerVO> records = qualityLedgerMapper
                .pageByBatch(batch, pageSize, (long) (page - 1) * pageSize)
                .stream()
                .map(row -> new QualityLedgerVO(row.id(), row.importTaskCode(), row.issueType(),
                        row.recordCount(), row.action(), row.ruleCode(), row.handledBy(),
                        row.handledAt()))
                .toList();
        return new PageVO<>(records, total);
    }

    private static void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, message);
        }
    }
}
