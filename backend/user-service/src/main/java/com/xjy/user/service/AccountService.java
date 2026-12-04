package com.xjy.user.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xjy.user.auth.TokenBlacklist;
import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.AccountCreateCommand;
import com.xjy.user.model.AccountUpdateCommand;
import com.xjy.user.model.AccountVO;
import com.xjy.user.model.SysAccount;
import com.xjy.user.security.DataScope;
import com.xjy.user.security.RoleCode;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 账号管理：创建/维护/启停/密码重置/强制下线，停用与凭证变更同步写用户级吊销。
 * Implements: spec.md#REQ-02、AC-65、AC-73；plan.md#3.2 /admin/accounts、#2.5 账号停用/强制下线。
 */
@Service
public class AccountService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final Pattern PASSWORD_RULE = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{8,}$");
    private static final String PASSWORD_MESSAGE = "密码需 8 位以上且包含字母和数字";

    private final SysAccountMapper accountMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenBlacklist tokenBlacklist;
    private final Duration sessionTtl;

    public AccountService(SysAccountMapper accountMapper, PasswordEncoder passwordEncoder,
                          TokenBlacklist tokenBlacklist,
                          @Value("${auth.jwt.remember-me-ttl:7d}") Duration sessionTtl) {
        this.accountMapper = accountMapper;
        this.passwordEncoder = passwordEncoder;
        this.tokenBlacklist = tokenBlacklist;
        this.sessionTtl = sessionTtl;
    }

    public Page<AccountVO> list(long page, long size) {
        return list(page, size, null, null, null);
    }

    /** 账号列表：支持姓名/账号/部门/工号关键字、角色与状态筛选（原型账号列表筛选条）。 */
    public Page<AccountVO> list(long page, long size, String keyword, String roleCode,
                                String status) {
        var query = Wrappers.<SysAccount>lambdaQuery();
        if (keyword != null && !keyword.isBlank()) {
            String value = keyword.trim();
            query.and(wrapper -> wrapper.like(SysAccount::getName, value)
                    .or().like(SysAccount::getAccountName, value)
                    .or().like(SysAccount::getDepartment, value)
                    .or().like(SysAccount::getEmployeeNo, value));
        }
        if (roleCode != null && !roleCode.isBlank()) {
            String role = roleCode.trim();
            validateRole(role);
            query.eq(SysAccount::getRoleCode, role);
        }
        if (status != null && !status.isBlank()) {
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            if (!STATUS_ACTIVE.equals(normalized) && !STATUS_DISABLED.equals(normalized)) {
                throw new ApiException(ErrorCode.PARAM_INVALID,
                        "账号状态仅支持 ACTIVE/DISABLED：" + status);
            }
            query.eq(SysAccount::getStatus, normalized);
        }
        query.orderByAsc(SysAccount::getId);
        Page<SysAccount> result = accountMapper.selectPage(new Page<>(page, size), query);
        Page<AccountVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(result.getRecords().stream().map(AccountService::toVO).toList());
        return voPage;
    }

    public AccountVO create(AccountCreateCommand command) {
        validateRequired(command.name(), command.accountName(), command.employeeNo(),
                command.department(), command.city());
        validatePassword(command.password());
        validateRoleAndScope(command.roleCode(), command.dataScope());
        String accountName = command.accountName().trim();
        if (accountMapper.selectOne(Wrappers.<SysAccount>lambdaQuery()
                .eq(SysAccount::getAccountName, accountName)) != null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "登录账号已存在");
        }

        SysAccount account = new SysAccount();
        account.setAccountName(accountName);
        account.setName(command.name());
        account.setEmployeeNo(command.employeeNo());
        account.setDepartment(command.department());
        account.setCity(command.city());
        account.setRoleCode(command.roleCode());
        account.setDataScope(command.dataScope());
        account.setPermissionNote(command.permissionNote());
        account.setStatus(STATUS_ACTIVE);
        account.setPasswordHash(passwordEncoder.encode(command.password()));
        accountMapper.insert(account);
        return toVO(account);
    }

    public AccountVO update(long id, AccountUpdateCommand command) {
        validateRequired(command.name(), command.employeeNo(), command.department(), command.city());
        validateRoleAndScope(command.roleCode(), command.dataScope());
        SysAccount account = requireAccount(id);

        boolean roleOrScopeChanged = !Objects.equals(account.getRoleCode(), command.roleCode())
                || !Objects.equals(account.getDataScope(), command.dataScope());
        account.setName(command.name());
        account.setEmployeeNo(command.employeeNo());
        account.setDepartment(command.department());
        account.setCity(command.city());
        account.setRoleCode(command.roleCode());
        account.setDataScope(command.dataScope());
        account.setPermissionNote(command.permissionNote());
        accountMapper.updateById(account);
        if (roleOrScopeChanged) {
            tokenBlacklist.revokeUser(id, sessionTtl);
        }
        return toVO(account);
    }

    /**
     * 角色或数据范围变更属关键操作（REQ-74），需复核通过后生效。
     */
    public boolean requiresReview(long id, AccountUpdateCommand command) {
        SysAccount account = requireAccount(id);
        return !Objects.equals(account.getRoleCode(), command.roleCode())
                || !Objects.equals(account.getDataScope(), command.dataScope());
    }

    public void changeStatus(long id, String status) {
        if (!STATUS_ACTIVE.equals(status) && !STATUS_DISABLED.equals(status)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "账号状态仅支持 ACTIVE/DISABLED");
        }
        SysAccount account = requireAccount(id);
        account.setStatus(status);
        accountMapper.updateById(account);
        if (STATUS_DISABLED.equals(status)) {
            tokenBlacklist.revokeUser(id, sessionTtl);
        }
    }

    public void resetPassword(long id, String newPassword) {
        validatePassword(newPassword);
        SysAccount account = requireAccount(id);
        account.setPasswordHash(passwordEncoder.encode(newPassword));
        accountMapper.updateById(account);
        tokenBlacklist.revokeUser(id, sessionTtl);
    }

    public void forceLogout(long id) {
        requireAccount(id);
        tokenBlacklist.revokeUser(id, sessionTtl);
    }

    private SysAccount requireAccount(long id) {
        SysAccount account = accountMapper.selectById(id);
        if (account == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "账号不存在");
        }
        return account;
    }

    private static void validatePassword(String password) {
        if (password == null || !PASSWORD_RULE.matcher(password).matches()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, PASSWORD_MESSAGE);
        }
    }

    private static void validateRoleAndScope(String roleCode, String dataScope) {
        validateRole(roleCode);
        try {
            DataScope.fromCode(dataScope);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "数据范围不合法：" + dataScope);
        }
    }

    private static void validateRole(String roleCode) {
        try {
            RoleCode.fromCode(roleCode);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "角色编码不合法：" + roleCode);
        }
    }

    private static void validateRequired(String... values) {
        for (String value : values) {
            if (value == null || value.isBlank()) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "创建/维护账号的必填字段不能为空");
            }
        }
    }

    private static AccountVO toVO(SysAccount account) {
        String roleName = RoleCode.fromCode(account.getRoleCode()).getDisplayName();
        return new AccountVO(account.getId(), account.getAccountName(), account.getName(),
                account.getEmployeeNo(), account.getDepartment(), account.getCity(),
                account.getRoleCode(), roleName, account.getDataScope(),
                account.getPermissionNote(), account.getStatus(), account.getLastLoginAt());
    }
}
