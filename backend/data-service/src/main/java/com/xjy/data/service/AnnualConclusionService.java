package com.xjy.data.service;

import com.xjy.context.UserContext;
import com.xjy.data.client.AiClient;
import com.xjy.data.mapper.AchievementLedgerMapper;
import com.xjy.data.model.AchievementRow;
import com.xjy.data.model.AnnualConclusionAiRequest;
import com.xjy.data.model.AnnualConclusionAiResult;
import com.xjy.data.model.AnnualStatsVO;
import com.xjy.data.model.AnnualStatsVO.PracticeCard;
import com.xjy.data.model.AnnualStatsVO.RatioCard;
import com.xjy.data.model.JobDetailVO;
import com.xjy.data.model.KeyConclusion;
import com.xjy.data.model.SkillRankingVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.JobDetailService;
import com.xjy.data.stats.SkillRankingService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 年度关键结论生成：汇总年度统计卡、成果台账、岗位需求 Top5 与技能热度 Top5，
 * 调用 ai-service 生成 3~5 条结论；成功后事务内替换该年度旧结论，失败保留旧数据。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/api/v1/reports/annual-conclusions/generate`。
 */
@Service
public class AnnualConclusionService {

    private static final String PERMISSION_REPORT_COMPILE = "报告编制";
    private static final Set<String> ALLOWED_JUMP_REFS =
            Set.of("/analysis", "/reports", "/suggestions", "/courses");
    private static final Map<String, String> CATEGORY_LABELS = Map.of(
            "PROFESSION", "专业方向",
            "COURSE_CONTENT", "课程内容",
            "SKILL_POINT", "知识技能点",
            "PRACTICE_PROJECT", "实践项目",
            "TEACHING_RESOURCE", "教学资源");
    private static final int MAX_CONCLUSIONS = 5;
    private static final int MAX_ACHIEVEMENTS_IN_PROMPT = 20;
    private static final int MAX_CONCLUSION_LENGTH = 500;
    private static final int MAX_METRIC_LENGTH = 255;

    private final AiClient aiClient;
    private final AnnualStatsService annualStatsService;
    private final AchievementLedgerMapper achievementLedgerMapper;
    private final JobDetailService jobDetailService;
    private final SkillRankingService skillRankingService;
    private final AnnualConclusionStoreService storeService;

    public AnnualConclusionService(AiClient aiClient,
                                   AnnualStatsService annualStatsService,
                                   AchievementLedgerMapper achievementLedgerMapper,
                                   JobDetailService jobDetailService,
                                   SkillRankingService skillRankingService,
                                   AnnualConclusionStoreService storeService) {
        this.aiClient = aiClient;
        this.annualStatsService = annualStatsService;
        this.achievementLedgerMapper = achievementLedgerMapper;
        this.jobDetailService = jobDetailService;
        this.skillRankingService = skillRankingService;
        this.storeService = storeService;
    }

    public List<KeyConclusion> generate(Integer year, UserContext.CurrentUser user) {
        if (user == null) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少登录用户上下文");
        }
        if (!user.permPoints().contains(PERMISSION_REPORT_COMPILE)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少报告编制权限");
        }
        int targetYear = year == null ? LocalDate.now().getYear() : year;
        if (targetYear < 2000 || targetYear > 2100) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "统计年度不合法: " + targetYear);
        }

        String summary;
        try {
            summary = buildSummary(targetYear);
        } catch (ApiException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "年度数据汇总失败：" + messageOf(ex));
        }

        List<AnnualConclusionAiResult> results;
        try {
            results = aiClient.generateAnnualConclusions(
                    new AnnualConclusionAiRequest(targetYear, summary));
        } catch (RuntimeException ex) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "年度关键结论生成失败：" + messageOf(ex));
        }
        List<KeyConclusion> conclusions = normalize(results);
        if (conclusions.isEmpty()) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "模型未返回有效的年度关键结论");
        }
        storeService.replace(targetYear, conclusions);
        return conclusions;
    }

    /** 汇总年度数据为提示词摘要：统计卡、成果台账、岗位需求 Top5 与技能热度 Top5。 */
    private String buildSummary(int year) {
        AnnualStatsVO stats = annualStatsService.annualStats(year);
        StringBuilder text = new StringBuilder()
                .append("年度=").append(year)
                .append("；建议执行率=").append(ratioText(stats.suggestionExecution()))
                .append("；课程更新完成率=").append(ratioText(stats.courseUpdateCompletion()))
                .append("；实践项目=").append(practiceText(stats.practiceProject()))
                .append("。");

        DashboardFilter filter = new DashboardFilter(
                DashboardFilter.PeriodType.YEAR, String.valueOf(year), null, null, null);
        List<JobDetailVO> jobs = jobDetailService.jobDetails(filter, 1, 5).records();
        text.append("岗位需求Top5：");
        if (jobs == null || jobs.isEmpty()) {
            text.append("无有效岗位数据");
        } else {
            for (int index = 0; index < jobs.size(); index++) {
                if (index > 0) {
                    text.append("、");
                }
                JobDetailVO job = jobs.get(index);
                text.append(job.jobName()).append("(").append(job.demandCount()).append(")");
            }
        }

        SkillRankingVO ranking = skillRankingService.ranking(filter, 5);
        text.append("。技能热度Top5：");
        if (ranking == null || ranking.items() == null || ranking.items().isEmpty()) {
            text.append("无技能数据");
        } else {
            for (int index = 0; index < ranking.items().size(); index++) {
                if (index > 0) {
                    text.append("、");
                }
                SkillRankingVO.RankingItem item = ranking.items().get(index);
                text.append(item.tagName()).append("(热度=").append(item.heatScore())
                        .append(", 同比=").append(item.growthRatePercent()).append("%)");
            }
        }

        List<AchievementRow> achievements = achievementLedgerMapper.listAchievements(year);
        text.append("。成果台账：");
        if (achievements == null || achievements.isEmpty()) {
            text.append("无成果台账数据");
        } else {
            int limit = Math.min(achievements.size(), MAX_ACHIEVEMENTS_IN_PROMPT);
            for (int index = 0; index < limit; index++) {
                AchievementRow row = achievements.get(index);
                if (index > 0) {
                    text.append("；");
                }
                text.append(index + 1).append(") ")
                        .append(CATEGORY_LABELS.getOrDefault(row.category(), row.category()))
                        .append("｜").append(row.achievementName())
                        .append("｜本年完成=").append(value(row.yearlyCompleted()))
                        .append("｜累计=").append(value(row.cumulative()))
                        .append("｜进度=").append(row.progressPct() == null ? "无法计算"
                                : row.progressPct() + "%")
                        .append("｜状态=").append(row.achStatus() == null ? "—" : row.achStatus());
            }
        }
        return text.toString();
    }

    /** 过滤空结论、限制条数、校验跳转白名单并截断超长文本。 */
    private static List<KeyConclusion> normalize(List<AnnualConclusionAiResult> results) {
        if (results == null || results.isEmpty()) {
            return List.of();
        }
        List<KeyConclusion> conclusions = new ArrayList<>(results.size());
        for (AnnualConclusionAiResult result : results) {
            String conclusion = result == null ? null : trimToNull(result.conclusion());
            String supportMetric = result == null ? null : trimToNull(result.supportMetric());
            if (conclusion == null || supportMetric == null) {
                continue;
            }
            String jumpRef = result.jumpRef() == null ? null : result.jumpRef().trim();
            if (jumpRef == null || !ALLOWED_JUMP_REFS.contains(jumpRef)) {
                jumpRef = "/analysis";
            }
            conclusions.add(new KeyConclusion(truncate(conclusion, MAX_CONCLUSION_LENGTH),
                    truncate(supportMetric, MAX_METRIC_LENGTH), jumpRef));
            if (conclusions.size() >= MAX_CONCLUSIONS) {
                break;
            }
        }
        return conclusions;
    }

    private static String ratioText(RatioCard card) {
        if (card == null) {
            return "无数据";
        }
        if (card.percent() == null) {
            return "无法计算（" + card.numerator() + "/" + card.denominator() + "）";
        }
        return card.percent().stripTrailingZeros().toPlainString() + "%（"
                + card.numerator() + "/" + card.denominator() + "）";
    }

    private static String practiceText(PracticeCard card) {
        if (card == null) {
            return "无数据";
        }
        return "本年完成" + value(card.yearlyCompleted()) + "项、累计"
                + value(card.cumulative()) + "项、资源完备度"
                + (card.resourceCompletenessPercent() == null ? "无法计算"
                : card.resourceCompletenessPercent() + "%");
    }

    private static String value(Integer value) {
        return value == null ? "—" : String.valueOf(value);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private static String messageOf(RuntimeException ex) {
        return ex.getMessage() == null ? "未知错误" : ex.getMessage();
    }
}
