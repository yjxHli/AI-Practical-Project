package com.xjy.gateway.config;

import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;

import java.util.List;
import java.util.Optional;

/**
 * 审计路径 → 操作文案映射（按 HTTP 方法 + Ant 路径模式，可扩展）。
 * Implements: plan.md#4.3 审计（路径→操作内容映射，网关统一拦截）；spec.md#REQ-64、AC-66。
 */
@Component
public class AuditPathMapping {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private static final List<Rule> RULES = List.of(
            new Rule("POST", "/api/v1/admin/accounts", "创建账号"),
            new Rule("PUT", "/api/v1/admin/accounts/**", "维护账号"),
            new Rule("POST", "/api/v1/admin/accounts/*/force-logout", "强制下线账号"),
            new Rule("POST", "/api/v1/admin/approvals", "提交复核单"),
            new Rule("POST", "/api/v1/admin/approvals/*/approve", "复核通过"),
            new Rule("POST", "/api/v1/admin/approvals/*/reject", "复核驳回"),
            new Rule("PUT", "/api/v1/admin/params/**", "参数配置变更"),
            new Rule("POST", "/api/v1/admin/models/**", "模型接入配置"),
            new Rule("PUT", "/api/v1/admin/models/**", "模型配置变更"),
            new Rule("DELETE", "/api/v1/admin/models/**", "删除模型配置"),
            new Rule("POST", "/api/v1/imports/**", "导入操作"),
            new Rule("PUT", "/api/v1/imports/**", "导入操作"),
            new Rule("DELETE", "/api/v1/imports/**", "删除导入任务"),
            new Rule("PUT", "/api/v1/data/records/**", "数据质量维护"),
            new Rule("DELETE", "/api/v1/data/records/**", "数据质量维护"),
            new Rule("POST", "/api/v1/skill-tags", "新增技能标签"),
            new Rule("POST", "/api/v1/skill-tags/merge", "合并技能标签"),
            new Rule("PUT", "/api/v1/skill-tags/**", "技能标签维护"),
            new Rule("POST", "/api/v1/courses/**", "课程维护"),
            new Rule("PUT", "/api/v1/course-systems/**", "课程体系维护"),
            new Rule("POST", "/api/v1/course-updates/**", "课程变更提交"),
            new Rule("POST", "/api/v1/audit/reports/export", "审计报表导出"),
            new Rule("POST", "/api/v1/reports/**", "报告编制"),
            new Rule("POST", "/api/v1/suggestions/**", "建议审阅确认"));

    public Optional<String> resolve(String method, String path) {
        if (method == null || path == null) {
            return Optional.empty();
        }
        return RULES.stream()
                .filter(rule -> rule.method().equalsIgnoreCase(method) && MATCHER.match(rule.pattern(), path))
                .map(Rule::operation)
                .findFirst();
    }

    private record Rule(String method, String pattern, String operation) {
    }
}
