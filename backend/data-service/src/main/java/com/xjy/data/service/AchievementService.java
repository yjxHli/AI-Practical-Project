package com.xjy.data.service;

import com.xjy.data.mapper.AchievementLedgerMapper;
import com.xjy.data.model.AchievementRow;
import com.xjy.data.model.AchievementVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 年度建设成果台账：五类成果（专业方向/课程内容/知识技能点/实践项目/教学资源）自动汇总展示。
 * 口径唯一来源 achievement_ledger（item_kind=ACHIEVEMENT），按年度读取、不伪造历史数据。
 * Implements: spec.md#REQ-62、AC-64；plan.md#3.2 `/api/v1/achievements`。
 */
@Service
public class AchievementService {

    private static final Map<String, String> CATEGORY_LABELS = Map.of(
            "PROFESSION", "专业方向",
            "COURSE_CONTENT", "课程内容",
            "SKILL_POINT", "知识技能点",
            "PRACTICE_PROJECT", "实践项目",
            "TEACHING_RESOURCE", "教学资源");

    private final AchievementLedgerMapper achievementLedgerMapper;

    public AchievementService(AchievementLedgerMapper achievementLedgerMapper) {
        this.achievementLedgerMapper = achievementLedgerMapper;
    }

    public List<AchievementVO> achievements(Integer year) {
        int targetYear = year == null ? LocalDate.now().getYear() : year;
        if (targetYear < 2000 || targetYear > 2100) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "成果年度不合法: " + targetYear);
        }
        return achievementLedgerMapper.listAchievements(targetYear).stream()
                .map(this::toVO)
                .toList();
    }

    private AchievementVO toVO(AchievementRow row) {
        return new AchievementVO(row.category(),
                CATEGORY_LABELS.getOrDefault(row.category(), row.category()),
                row.achievementName(), row.yearlyCompleted(), row.cumulative(),
                row.responsibleOrg(), row.progressPct(), row.achStatus());
    }
}
