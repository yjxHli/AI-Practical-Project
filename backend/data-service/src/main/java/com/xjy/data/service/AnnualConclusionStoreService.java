package com.xjy.data.service;

import com.xjy.data.mapper.AchievementLedgerMapper;
import com.xjy.data.model.KeyConclusion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 年度关键结论持久化：按年度删除旧结论并写入新结论（同一事务）。
 * Implements: spec.md#REQ-59、AC-61；db-design.md TABLE-29。
 */
@Service
public class AnnualConclusionStoreService {

    private final AchievementLedgerMapper achievementLedgerMapper;

    public AnnualConclusionStoreService(AchievementLedgerMapper achievementLedgerMapper) {
        this.achievementLedgerMapper = achievementLedgerMapper;
    }

    @Transactional
    public void replace(int year, List<KeyConclusion> conclusions) {
        achievementLedgerMapper.deleteConclusions(year);
        for (KeyConclusion conclusion : conclusions) {
            achievementLedgerMapper.insertConclusion(year, conclusion.conclusion(),
                    conclusion.supportMetric(), conclusion.jumpRef());
        }
    }
}
