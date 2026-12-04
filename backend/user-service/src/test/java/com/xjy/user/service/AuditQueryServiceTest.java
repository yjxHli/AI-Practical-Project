package com.xjy.user.service;

import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.model.AuditExportCommand;
import com.xjy.user.model.AuditLogVO;
import com.xjy.user.model.LoginRecordVO;
import com.xjy.user.model.OperationLog;
import com.xjy.web.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 审计日志查询与导出测试（T035）。
 * Implements: spec.md#REQ-64、AC-66；plan.md#3.2 /api/v1/audit/**。
 */
class AuditQueryServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 27, 10, 0);

    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);
    private final Clock clock =
            Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final AuditQueryService auditQueryService = new AuditQueryService(operationLogMapper, clock);

    @Test
    @DisplayName("AC-66 操作日志：按时间倒序分页，仅查询 90 天内记录")
    void ac66_operationLogs_pagedDescWithinRetention() {
        duringSelectPage(List.of(log(1L, "OPERATION", "zhangsan", "新建账号",
                LocalDateTime.of(2026, 11, 27, 9, 0))));

        Page<AuditLogVO> page = auditQueryService.operationLogs(null, 2, 5);

        assertThat(page.getCurrent()).isEqualTo(2);
        assertThat(page.getSize()).isEqualTo(5);
        assertThat(page.getRecords()).extracting(AuditLogVO::operateContent).containsExactly("新建账号");
        assertThat(page.getRecords().get(0).accountName()).isEqualTo("zhangsan");

        Wrapper<OperationLog> wrapper = capturedPageWrapper();
        assertThat(wrapper.getSqlSegment())
                .contains("log_type").contains("operate_time").containsIgnoringCase("order by");
        Map<String, Object> params = ((AbstractWrapper<?, ?, ?>) wrapper).getParamNameValuePairs();
        assertThat(params.values()).contains("OPERATION", NOW.minusDays(90));
    }

    @Test
    @DisplayName("AC-66 登录审计：按账号关键字筛选，仅查询 90 天内记录")
    void ac66_loginRecords_filteredByKeywordWithinRetention() {
        duringSelectPage(List.of(log(3L, "LOGIN", "zhangsan", "登录成功",
                LocalDateTime.of(2026, 11, 27, 8, 30))));

        Page<LoginRecordVO> page = auditQueryService.loginRecords("zhang", 1, 10);

        LoginRecordVO record = page.getRecords().get(0);
        assertThat(record.accountName()).isEqualTo("zhangsan");
        assertThat(record.operateContent()).isEqualTo("登录成功");

        Wrapper<OperationLog> wrapper = capturedPageWrapper();
        assertThat(wrapper.getSqlSegment()).contains("log_type").contains("operate_time");
        Map<String, Object> params = ((AbstractWrapper<?, ?, ?>) wrapper).getParamNameValuePairs();
        assertThat(params.values()).contains("LOGIN", NOW.minusDays(90), "%zhang%");
    }

    @Test
    @DisplayName("AC-30 审计报表导出：操作日志 CSV 文件流")
    void ac30_exportOperationLogs_returnsCsvStream() {
        when(operationLogMapper.selectList(any())).thenReturn(List.of(
                log(1L, "OPERATION", "zhangsan", "新建账号", LocalDateTime.of(2026, 11, 1, 9, 0))));

        byte[] bytes = auditQueryService.export(new AuditExportCommand("OPERATION", 30));

        String csv = new String(bytes, StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv).contains("账号").contains("zhangsan").contains("新建账号");
        verify(operationLogMapper).selectList(any());
    }

    @Test
    @DisplayName("AC-30 审计报表导出：登录审计 CSV 文件流")
    void ac30_exportLoginRecords_returnsCsvStream() {
        when(operationLogMapper.selectList(any())).thenReturn(List.of(
                loginLog(2L, "zhangsan", "SUCCESS", "登录成功", LocalDateTime.of(2026, 11, 2, 8, 0))));

        String csv = new String(auditQueryService.export(new AuditExportCommand("LOGIN", null)),
                StandardCharsets.UTF_8);

        assertThat(csv).contains("登录结果").contains("zhangsan").contains("SUCCESS");
    }

    @Test
    @DisplayName("AC-30 审计报表导出：类型或时间范围非法显式拒绝")
    void ac30_export_invalidTypeOrRangeRejected() {
        assertThatThrownBy(() -> auditQueryService.export(new AuditExportCommand("UNKNOWN", null)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> auditQueryService.export(new AuditExportCommand("OPERATION", 0)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> auditQueryService.export(new AuditExportCommand("OPERATION", 91)))
                .isInstanceOf(ApiException.class);
    }

    @SuppressWarnings("unchecked")
    private void duringSelectPage(List<OperationLog> records) {
        when(operationLogMapper.selectPage(any(), any())).thenAnswer(invocation -> {
            Page<OperationLog> page = invocation.getArgument(0);
            page.setRecords(records);
            page.setTotal(records.size());
            return page;
        });
    }

    @SuppressWarnings("unchecked")
    private Wrapper<OperationLog> capturedPageWrapper() {
        ArgumentCaptor<Wrapper<OperationLog>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(operationLogMapper).selectPage(any(), captor.capture());
        return captor.getValue();
    }

    private static OperationLog log(long id, String logType, String accountName, String content,
                                    LocalDateTime operateTime) {
        OperationLog log = new OperationLog();
        log.setId(id);
        log.setLogType(logType);
        log.setAccountId(7L);
        log.setAccountName(accountName);
        log.setOperateContent(content);
        log.setOperateTime(operateTime);
        log.setRequestPath("/api/v1/admin/accounts");
        log.setTraceId("trace-" + id);
        return log;
    }

    private static OperationLog loginLog(long id, String accountName, String loginResult,
                                         String content, LocalDateTime operateTime) {
        OperationLog log = log(id, "LOGIN", accountName, content, operateTime);
        log.setLoginResult(loginResult);
        log.setEmployeeNo("E001");
        log.setClientInfo("Chrome/Windows");
        return log;
    }
}
