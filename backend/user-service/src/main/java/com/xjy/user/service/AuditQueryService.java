package com.xjy.user.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.model.AuditExportCommand;
import com.xjy.user.model.AuditLogVO;
import com.xjy.user.model.LoginRecordVO;
import com.xjy.user.model.OperationLog;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 审计查询与导出：操作日志/登录审计按时间倒序分页、仅 90 天保留窗口内可见，报表导出为 CSV 文件流。
 * Implements: spec.md#REQ-24、REQ-25、REQ-64、AC-30、AC-66；plan.md#3.2 /api/v1/audit/**。
 */
@Service
public class AuditQueryService {

    public static final int RETENTION_DAYS = 90;

    private static final String LOG_TYPE_OPERATION = "OPERATION";
    private static final String LOG_TYPE_LOGIN = "LOGIN";
    private static final String CSV_BOM = "\uFEFF";
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final OperationLogMapper operationLogMapper;
    private final Clock clock;

    public AuditQueryService(OperationLogMapper operationLogMapper, Clock clock) {
        this.operationLogMapper = operationLogMapper;
        this.clock = clock;
    }

    public Page<AuditLogVO> operationLogs(String keyword, long page, long size) {
        Page<OperationLog> result = operationLogMapper.selectPage(new Page<>(page, size),
                operationQuery(keyword, retentionStart()));
        Page<AuditLogVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(result.getRecords().stream().map(AuditQueryService::toLogVO).toList());
        return voPage;
    }

    public Page<LoginRecordVO> loginRecords(String keyword, long page, long size) {
        Page<OperationLog> result = operationLogMapper.selectPage(new Page<>(page, size),
                loginQuery(keyword, retentionStart()));
        Page<LoginRecordVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(result.getRecords().stream().map(AuditQueryService::toLoginVO).toList());
        return voPage;
    }

    /**
     * 导出审计报表：CSV 文件流（UTF-8 BOM，便于 Excel 直接打开）；类型/时间范围非法显式拒绝。
     */
    public byte[] export(AuditExportCommand command) {
        String type = command == null ? null : command.type();
        boolean login = LOG_TYPE_LOGIN.equalsIgnoreCase(type);
        if (!login && type != null && !type.isBlank() && !LOG_TYPE_OPERATION.equalsIgnoreCase(type)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "不支持的审计报表类型：" + type);
        }
        Integer range = command == null ? null : command.range();
        int days = range == null ? RETENTION_DAYS : range;
        if (days < 1 || days > RETENTION_DAYS) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "导出时间范围须为 1~90 天");
        }

        LocalDateTime from = LocalDateTime.now(clock).minusDays(days);
        List<OperationLog> rows = operationLogMapper.selectList(
                login ? loginQuery(null, from) : operationQuery(null, from));
        return buildCsv(login, rows);
    }

    private LocalDateTime retentionStart() {
        return LocalDateTime.now(clock).minusDays(RETENTION_DAYS);
    }

    private static QueryWrapper<OperationLog> operationQuery(String keyword, LocalDateTime from) {
        QueryWrapper<OperationLog> wrapper = Wrappers.<OperationLog>query()
                .eq("log_type", LOG_TYPE_OPERATION)
                .ge("operate_time", from)
                .orderByDesc("operate_time");
        if (hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like("account_name", value).or().like("operate_content", value));
        }
        return wrapper;
    }

    private static QueryWrapper<OperationLog> loginQuery(String keyword, LocalDateTime from) {
        QueryWrapper<OperationLog> wrapper = Wrappers.<OperationLog>query()
                .eq("log_type", LOG_TYPE_LOGIN)
                .ge("operate_time", from)
                .orderByDesc("operate_time");
        if (hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like("account_name", value).or().like("employee_no", value));
        }
        return wrapper;
    }

    private static AuditLogVO toLogVO(OperationLog log) {
        return new AuditLogVO(log.getId(), log.getAccountId(), log.getEmployeeNo(), log.getAccountName(),
                log.getOperateTime(), log.getOperateContent(), log.getRequestPath(), log.getTraceId());
    }

    private static LoginRecordVO toLoginVO(OperationLog log) {
        return new LoginRecordVO(log.getId(), log.getAccountName(), log.getEmployeeNo(),
                log.getLoginResult(), log.getClientInfo(), log.getOperateTime(),
                log.getOperateContent(), log.getTraceId());
    }

    private static byte[] buildCsv(boolean login, List<OperationLog> rows) {
        StringBuilder csv = new StringBuilder();
        csv.append(login
                ? "账号,工号,登录结果,登录时间,操作内容,客户端,链路ID\r\n"
                : "账号,工号,操作时间,操作内容,请求路径,链路ID\r\n");
        for (OperationLog row : rows) {
            if (login) {
                csv.append(csvLine(row.getAccountName(), row.getEmployeeNo(), row.getLoginResult(),
                        format(row.getOperateTime()), row.getOperateContent(), row.getClientInfo(),
                        row.getTraceId()));
            } else {
                csv.append(csvLine(row.getAccountName(), row.getEmployeeNo(),
                        format(row.getOperateTime()), row.getOperateContent(), row.getRequestPath(),
                        row.getTraceId()));
            }
            csv.append("\r\n");
        }
        return (CSV_BOM + csv).getBytes(StandardCharsets.UTF_8);
    }

    private static String csvLine(String... cells) {
        return Arrays.stream(cells).map(AuditQueryService::escape).collect(Collectors.joining(","));
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        String escaped = value.replace("\"", "\"\"");
        return escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")
                ? "\"" + escaped + "\""
                : escaped;
    }

    private static String format(LocalDateTime time) {
        return time == null ? "" : TIME_FORMAT.format(time);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
