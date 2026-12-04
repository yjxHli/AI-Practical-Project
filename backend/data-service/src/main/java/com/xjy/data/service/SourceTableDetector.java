package com.xjy.data.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 来源表识别：按表头签名识别 A~G 来源表，来源标识形如 CnOpenData-A。
 * 签名取自 plan.md#3.2 多来源表导入映射（v3.22）中各表字段差异；
 * 仅当最佳签名唯一且命中 ≥2 个特征列时判定，否则返回 null（未知/歧义不误判）。
 * Implements: spec.md#REQ-04、AC-04、AC-77；plan.md#3.2、T310。
 */
public final class SourceTableDetector {

    private static final String SOURCE_PREFIX = "CnOpenData-";
    private static final int MIN_SCORE = 2;

    private static final Map<String, Set<String>> SIGNATURES = signatures();

    private SourceTableDetector() {
    }

    /** 识别来源表标识（CnOpenData-A~G）；无法唯一识别时返回 null，由调用方按人工导入处理。 */
    public static String detect(List<String> headers) {
        if (headers == null || headers.isEmpty()) {
            return null;
        }
        Set<String> normalized = headers.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(header -> !header.isEmpty())
                .collect(Collectors.toSet());
        if (normalized.isEmpty()) {
            return null;
        }

        String best = null;
        int bestScore = 0;
        boolean tied = false;
        for (Map.Entry<String, Set<String>> entry : SIGNATURES.entrySet()) {
            int score = (int) entry.getValue().stream().filter(normalized::contains).count();
            if (score > bestScore) {
                best = entry.getKey();
                bestScore = score;
                tied = false;
            } else if (score == bestScore && score > 0) {
                tied = true;
            }
        }
        if (best == null || bestScore < MIN_SCORE || tied) {
            return null;
        }
        return SOURCE_PREFIX + best;
    }

    private static Map<String, Set<String>> signatures() {
        // 签名依据「CnOpenData 线上招聘网站信息数据」A~G 分页真实表头（plan.md#3.2 多来源表口径）。
        return Map.of(
                "A", Set.of("行业", "职位描述", "公司简介", "公司规模", "公司地址", "职位状态",
                        "经验", "学历"),
                "B", Set.of("职位标签", "相关福利", "发布时间", "工作地点所在区域",
                        "关联公司名称", "所属部门", "语言要求"),
                "C", Set.of("福利", "工作年限", "年龄要求", "语言要求", "职位类型", "学历要求",
                        "专业要求", "性别要求", "工作地点所在区域", "下属人数"),
                "D", Set.of("岗位职责", "年龄", "联系人", "联系电话", "关联公司名称", "公司福利"),
                "E", Set.of("职位描述", "学历要求", "待遇", "招聘人数", "关联公司名称"),
                "F", Set.of("职位描述", "职位简述", "福利待遇", "发布时间", "工作地点所在区域",
                        "工作地址", "人力资源机构信息", "人力资源机构认证信息", "代招关系认证",
                        "招聘人数"),
                "G", Set.of("所在城市", "所在省份", "所在区域", "工作地址", "岗位描述",
                        "工作年限", "福利"));
    }
}
