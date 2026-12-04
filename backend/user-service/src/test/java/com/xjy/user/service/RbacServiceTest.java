package com.xjy.user.service;

import com.xjy.auth.AuthPrincipal;
import com.xjy.user.auth.JwtService;
import com.xjy.user.auth.TokenBlacklist;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.MeResult;
import com.xjy.user.model.SysAccount;
import com.xjy.user.security.DataScope;
import com.xjy.user.security.PermissionPoint;
import com.xjy.user.security.RolePermissionRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * RBAC 权限点、角色隔离与数据范围测试（T029）。
 * Implements: spec.md#REQ-63、AC-03、AC-74；plan.md#1.2 UH-14、#3.1。
 */
class RbacServiceTest {

    private static final String SECRET = "user-service-test-secret-0123456789abcdef-0123456789";

    private final RolePermissionRegistry registry = new RolePermissionRegistry();

    @Test
    @DisplayName("AC-03/AC-74 六类角色功能隔离：教师不可见系统管理与数据导入")
    void ac03_ac74_teacherCannotSeeAdminOrImport() {
        assertThat(registry.permissionLabels("TEACHER")).containsExactly("资源下载");
        assertThat(registry.permissionLabels("TEACHER")).doesNotContain("账号管理", "数据导入");
        assertThat(registry.permissionLabels("SYS_ADMIN"))
                .contains("账号管理", "参数配置", "任务调度", "备份恢复", "模型配置", "关键操作复核");
    }

    @Test
    @DisplayName("AC-03 六类角色职责隔离：审计只读、安全复核、专业审阅、数据治理各守边界")
    void ac03_sixRoles_areIsolatedByDuty() {
        assertThat(registry.permissionLabels("AUDITOR"))
                .containsExactlyInAnyOrder("审计查看", "审计导出");
        assertThat(registry.permissionLabels("SEC_ADMIN")).containsExactly("关键操作复核");
        assertThat(registry.permissionLabels("MAJOR_LEADER"))
                .containsExactlyInAnyOrder("建议审阅确认", "报告审阅", "评审意见");
        assertThat(registry.permissionLabels("DATA_ANALYST"))
                .containsExactlyInAnyOrder("数据导入", "数据质量管理", "标签维护", "标签校正", "报告编制");
    }

    @Test
    @DisplayName("REQ-63 权限点常量共 17 项（含任务调度/备份恢复占位）")
    void req63_seventeenPermissionPoints() {
        assertThat(registry.permissionPoints()).hasSize(17);
        assertThat(registry.permissionPoints()).extracting(PermissionPoint::getLabel)
                .contains("任务调度", "备份恢复", "关键操作复核");
    }

    @Test
    @DisplayName("REQ-63 数据范围仅全校/只读汇总/全系统，非法值显式拒绝")
    void req63_dataScope_onlyThreeValues() {
        assertThat(DataScope.fromCode("SCHOOL")).isEqualTo(DataScope.SCHOOL);
        assertThat(DataScope.fromCode("READONLY")).isEqualTo(DataScope.READONLY);
        assertThat(DataScope.fromCode("ALL")).isEqualTo(DataScope.ALL);
        assertThatThrownBy(() -> DataScope.fromCode("MAJOR"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("REQ-63 角色与数据范围变更立即生效：/me 按当前账号数据返回")
    void req63_roleAndScopeChange_takesEffectImmediately() {
        SysAccountMapper accountMapper = mock(SysAccountMapper.class);
        OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);
        TokenBlacklist blacklist = mock(TokenBlacklist.class);
        JwtService jwtService =
                new JwtService(SECRET, Duration.ofHours(2), Duration.ofDays(7), blacklist);
        AuthService authService = new AuthService(accountMapper, operationLogMapper, jwtService,
                new BCryptPasswordEncoder(), registry,
                Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai")));

        String token = jwtService.issue(new AuthPrincipal(2L, "lisi",
                List.of("教师"), List.of("资源下载"), "SCHOOL", "jti-2"), false);

        SysAccount changed = new SysAccount();
        changed.setId(2L);
        changed.setAccountName("lisi");
        changed.setRoleCode("DATA_ANALYST");
        changed.setDataScope("ALL");
        changed.setCity("杭州");
        changed.setStatus("ACTIVE");
        when(accountMapper.selectById(2L)).thenReturn(changed);

        MeResult me = authService.me(token);

        assertThat(me.user().role()).isEqualTo("数据分析员");
        assertThat(me.permissionPoints()).contains("数据导入").doesNotContain("资源下载");
        assertThat(me.user().dataScope()).isEqualTo("ALL");
    }
}
