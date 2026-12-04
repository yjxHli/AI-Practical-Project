package com.xjy.user.service;

import com.xjy.user.auth.TokenBlacklist;
import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.AccountCreateCommand;
import com.xjy.user.model.AccountUpdateCommand;
import com.xjy.user.model.AccountVO;
import com.xjy.user.model.SysAccount;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 账号管理 Service 表格驱动测试（T027）。
 * Implements: spec.md#REQ-02、AC-65、AC-73；plan.md#3.2 AccountCreateCmd。
 */
class AccountServiceTest {

    private static final Duration SESSION_TTL = Duration.ofDays(7);
    private static final String RAW_PASSWORD = "Passw0rd1";

    private final SysAccountMapper accountMapper = mock(SysAccountMapper.class);
    private final TokenBlacklist tokenBlacklist = mock(TokenBlacklist.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final AccountService accountService =
            new AccountService(accountMapper, passwordEncoder, tokenBlacklist, SESSION_TTL);

    @BeforeEach
    void stubWrites() {
        when(accountMapper.insert(any(SysAccount.class))).thenReturn(1);
        when(accountMapper.updateById(any(SysAccount.class))).thenReturn(1);
    }

    @Test
    @DisplayName("AC-65 创建账号：即刻启用、密码哈希存储、所在城市落库（AC-73）")
    void ac65_createAccount_activeImmediatelyWithHashedPassword() {
        when(accountMapper.selectOne(any())).thenReturn(null);

        AccountVO vo = accountService.create(new AccountCreateCommand(
                "张三", " zhangsan ", RAW_PASSWORD, "E001", "信息中心", "杭州",
                "TEACHER", "SCHOOL", "仅课程查询"));

        assertThat(vo.status()).isEqualTo("ACTIVE");
        assertThat(vo.roleName()).isEqualTo("教师");
        assertThat(vo.city()).isEqualTo("杭州");

        ArgumentCaptor<SysAccount> captor = ArgumentCaptor.forClass(SysAccount.class);
        verify(accountMapper).insert(captor.capture());
        SysAccount saved = captor.getValue();
        assertThat(saved.getAccountName()).isEqualTo("zhangsan");
        assertThat(saved.getStatus()).isEqualTo("ACTIVE");
        assertThat(saved.getPasswordHash()).isNotEqualTo(RAW_PASSWORD);
        assertThat(passwordEncoder.matches(RAW_PASSWORD, saved.getPasswordHash())).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"short1", "abcdefgh", "12345678"})
    @DisplayName("AC-65 密码规则：不足 8 位或缺字母/数字显式拒绝")
    void ac65_weakPassword_rejected(String weakPassword) {
        assertThatThrownBy(() -> accountService.create(new AccountCreateCommand(
                "张三", "zhangsan", weakPassword, "E001", "信息中心", "杭州",
                "TEACHER", "SCHOOL", null)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verifyNoInteractions(accountMapper);
    }

    @Test
    @DisplayName("AC-65 登录账号唯一：重复账号显式拒绝")
    void ac65_duplicateAccountName_rejected() {
        when(accountMapper.selectOne(any())).thenReturn(new SysAccount());

        assertThatThrownBy(() -> accountService.create(new AccountCreateCommand(
                "张三", "zhangsan", RAW_PASSWORD, "E001", "信息中心", "杭州",
                "TEACHER", "SCHOOL", null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID);
                    assertThat(ex.getMessage()).isEqualTo("登录账号已存在");
                });
    }

    @Test
    @DisplayName("AC-65 停用账号：立即写用户级吊销（已签发 token 失效）")
    void ac65_disableAccount_revokesUserSessions() {
        when(accountMapper.selectById(1L)).thenReturn(account("TEACHER", "SCHOOL", "ACTIVE"));

        accountService.changeStatus(1L, "DISABLED");

        ArgumentCaptor<SysAccount> captor = ArgumentCaptor.forClass(SysAccount.class);
        verify(accountMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("DISABLED");
        verify(tokenBlacklist).revokeUser(1L, SESSION_TTL);
    }

    @Test
    @DisplayName("AC-65 密码重置：重新哈希并吊销既有会话（修改后重新登录）")
    void ac65_resetPassword_revokesSessions() {
        when(accountMapper.selectById(1L)).thenReturn(account("TEACHER", "SCHOOL", "ACTIVE"));

        accountService.resetPassword(1L, "NewPassw0rd");

        ArgumentCaptor<SysAccount> captor = ArgumentCaptor.forClass(SysAccount.class);
        verify(accountMapper).updateById(captor.capture());
        assertThat(passwordEncoder.matches("NewPassw0rd", captor.getValue().getPasswordHash())).isTrue();
        verify(tokenBlacklist).revokeUser(1L, SESSION_TTL);
    }

    @Test
    @DisplayName("AC-65 强制下线：写用户级吊销")
    void ac65_forceLogout_revokesUserSessions() {
        when(accountMapper.selectById(1L)).thenReturn(account("TEACHER", "SCHOOL", "ACTIVE"));

        accountService.forceLogout(1L);

        verify(tokenBlacklist).revokeUser(1L, SESSION_TTL);
    }

    @Test
    @DisplayName("REQ-63 角色/数据范围变更：立即生效（吊销旧会话）")
    void req63_roleOrScopeChange_revokesOldSessions() {
        when(accountMapper.selectById(1L)).thenReturn(account("TEACHER", "SCHOOL", "ACTIVE"));

        accountService.update(1L, new AccountUpdateCommand(
                "张三", "E001", "信息中心", "杭州", "DATA_ANALYST", "ALL", null));

        verify(tokenBlacklist).revokeUser(1L, SESSION_TTL);
    }

    @Test
    @DisplayName("AC-65 账号不存在：404 显式失败")
    void ac65_missingAccount_notFound() {
        when(accountMapper.selectById(anyLong())).thenReturn(null);

        assertThatThrownBy(() -> accountService.changeStatus(99L, "DISABLED"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        verify(tokenBlacklist, org.mockito.Mockito.never()).revokeUser(eq(99L), any());
    }

    @Test
    @DisplayName("AC-65 非法状态值：400 显式拒绝")
    void ac65_invalidStatus_rejected() {
        assertThatThrownBy(() -> accountService.changeStatus(1L, "LOCKED"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    private static SysAccount account(String roleCode, String dataScope, String status) {
        SysAccount account = new SysAccount();
        account.setId(1L);
        account.setAccountName("zhangsan");
        account.setName("张三");
        account.setEmployeeNo("E001");
        account.setDepartment("信息中心");
        account.setCity("杭州");
        account.setRoleCode(roleCode);
        account.setDataScope(dataScope);
        account.setStatus(status);
        account.setPasswordHash("hash");
        return account;
    }
}
