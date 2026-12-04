package com.xjy.ai.service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 打标规则预判：优先用关键词规则判定 AI 协同岗位与岗位族，命中则跳过模型调用。
 * 规则只处理高置信场景；岗位族无法判断时返回未决策，由模型兜底。
 * Implements: spec.md#REQ-10、REQ-11、REQ-56；plan.md#5.2 打标成本优化。
 */
public final class RuleBasedTaggingClassifier {

    private static final Pattern AI_TOKEN = Pattern.compile("(?i)(^|[^a-z])ai([^a-z]|$)");

    private static final List<String> AI_KEYWORDS = List.of(
            "人工智能", "大模型", "llm", "aigc", "rag", "agent", "智能体",
            "机器学习", "深度学习", "神经网络", "提示词", "prompt", "微调",
            "向量数据库", "知识图谱", "计算机视觉", "自然语言处理", "生成式",
            "ai辅助", "ai工具", "ai开发", "ai应用", "ai相关");
    private static final List<String> AI_TEST_OPS_KEYWORDS = List.of(
            "测试", "qa", "质量", "运维", "sre", "部署", "监控", "自动化测试", "测试开发");

    private static final List<String> TEST_OPS_KEYWORDS = List.of(
            "测试工程师", "测试开发", "自动化测试", "质量保障", "qa", "运维",
            "sre", "devops", "系统运维", "网络运维", "安全运维", "实施运维", "技术支持");
    private static final List<String> DATA_AI_KEYWORDS = List.of(
            "数据分析", "数据开发", "数据工程", "数据挖掘", "数据仓库", "大数据",
            "算法工程师", "机器学习", "人工智能", "大模型", "llm", "aigc", "rag",
            "智能体", "计算机视觉", "自然语言处理", "推荐系统", "搜索算法",
            "ai应用", "ai开发", "ai工程");
    private static final List<String> SOFTWARE_RD_KEYWORDS = List.of(
            "软件开发", "后端开发", "前端开发", "全栈", "java开发", "python开发",
            "c++开发", "php开发", "go开发", "软件工程师", "研发工程师", "架构师",
            "程序员", "android开发", "ios开发", "web开发", "服务端开发",
            "客户端开发", "嵌入式开发", "游戏开发");
    private static final List<String> PRODUCT_DESIGN_KEYWORDS = List.of(
            "产品经理", "产品设计", "产品专员", "产品助理", "产品策划", "交互设计",
            "用户体验", "ux设计", "ui设计", "ui/ux", "视觉设计", "用户研究", "原型设计");
    private static final List<String> NON_COMPUTER_KEYWORDS = List.of(
            "销售", "客服", "行政", "人事", "财务", "会计", "市场", "运营",
            "美工", "教师", "讲师", "医生", "护士", "律师",
            "保安", "司机", "普工", "操作工", "分拣", "快递", "仓管", "餐饮",
            "服务员", "房产", "中介", "保险代理", "银行柜员", "文员");

    private RuleBasedTaggingClassifier() {
    }

    public record AiCollabDecision(boolean decided, boolean aiCollab, String subtype) {
    }

    public record FamilyDecision(boolean decided, String family) {
    }

    /** AI 协同规则：有 AI 关键词则直接判定；无 AI 关键词按非协同处理。 */
    public static AiCollabDecision aiCollab(String jobName, String jobDescription) {
        String text = text(jobName, jobDescription);
        if (!containsAiSignal(text)) {
            return new AiCollabDecision(true, false, null);
        }
        String subtype = containsAny(text, AI_TEST_OPS_KEYWORDS) ? "AI_TEST_OPS" : "AI_APP_DEV";
        return new AiCollabDecision(true, true, subtype);
    }

    /** 岗位族规则：测试运维 > 数据与 AI > 产品设计 > 软件研发 > 非计算机；无法判断时由模型兜底。 */
    public static FamilyDecision jobFamily(String jobName, String jobDescription) {
        String text = text(jobName, jobDescription);
        if (containsAny(text, TEST_OPS_KEYWORDS)) {
            return new FamilyDecision(true, "TEST_OPS");
        }
        if (containsAny(text, DATA_AI_KEYWORDS)) {
            return new FamilyDecision(true, "DATA_AI");
        }
        if (containsAny(text, PRODUCT_DESIGN_KEYWORDS)) {
            return new FamilyDecision(true, "PRODUCT_DESIGN");
        }
        if (containsAny(text, SOFTWARE_RD_KEYWORDS)) {
            return new FamilyDecision(true, "SOFTWARE_RD");
        }
        if (containsAny(text, NON_COMPUTER_KEYWORDS)) {
            return new FamilyDecision(true, null);
        }
        return new FamilyDecision(false, null);
    }

    private static boolean containsAiSignal(String text) {
        return AI_TOKEN.matcher(text).find() || containsAny(text, AI_KEYWORDS);
    }

    private static boolean containsAny(String text, List<String> keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static String text(String jobName, String jobDescription) {
        String name = jobName == null ? "" : jobName;
        String description = jobDescription == null ? "" : jobDescription;
        return (name + " " + description).toLowerCase(Locale.ROOT);
    }
}
