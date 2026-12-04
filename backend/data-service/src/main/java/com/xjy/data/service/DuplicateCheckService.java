package com.xjy.data.service;

import com.xjy.data.mapper.JobRecordMapper;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Set;

/**
 * 重复判定：按「岗位名称 + 公司名称 + 工作城市」归一（trim + 内部空白折叠 + 小写）后精确匹配；
 * 先到有效（INV-01），批内第 2 条起标记重复；判重结果按行返回，不做任务级废弃（INV-08）。
 * Implements: spec.md#REQ-05、AC-06、INV-01；plan.md#5.2 ①（2026-12-04 用户裁决 3 字段口径）。
 */
@Service
public class DuplicateCheckService {

    /** 归一规则单一出口（显式配置化）：连续空白折叠为单个空格。 */
    public static final String WHITESPACE_PATTERN = "\\s+";

    private static final String KEY_SEPARATOR = "\u0000";

    private final JobRecordMapper jobRecordMapper;

    public DuplicateCheckService(JobRecordMapper jobRecordMapper) {
        this.jobRecordMapper = jobRecordMapper;
    }

    /**
     * 判重并登记到批内集合。
     *
     * @return true=重复（库内有效记录命中或同批第 2 条起）
     */
    public boolean checkAndMark(String companyName, String jobName, String workCity,
                                Set<String> batchKeys) {
        String key = normalizeKey(companyName, jobName, workCity);
        if (!batchKeys.add(key)) {
            return true;
        }
        return jobRecordMapper.findActiveKeysByCompany(normalize(companyName)).stream()
                .anyMatch(existing -> key.equals(normalizeKey(
                        existing.companyName(), existing.jobName(), existing.workCity())));
    }

    /** 查找同公司同岗位同城市的首条有效记录（用于重复记录复用标签）。 */
    public Long findActiveCounterpartId(String companyName, String jobName, String workCity) {
        String key = normalizeKey(companyName, jobName, workCity);
        return jobRecordMapper.findActiveCounterparts(normalize(companyName), 0).stream()
                .filter(candidate -> key.equals(normalizeKey(
                        candidate.companyName(), candidate.jobName(), candidate.workCity())))
                .map(JobRecordMapper.ActiveCounterpart::id)
                .findFirst()
                .orElse(null);
    }

    public static String normalizeKey(String companyName, String jobName, String workCity) {
        return normalize(companyName) + KEY_SEPARATOR + normalize(jobName)
                + KEY_SEPARATOR + normalize(workCity);
    }

    /** trim → 内部连续空白折叠为单空格 → 小写（Locale.ROOT）。 */
    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().replaceAll(WHITESPACE_PATTERN, " ").toLowerCase(Locale.ROOT);
    }
}
