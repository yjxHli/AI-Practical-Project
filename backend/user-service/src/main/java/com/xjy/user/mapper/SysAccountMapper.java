package com.xjy.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xjy.user.model.SysAccount;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统账号 Mapper（sys_account）。
 * Implements: plan.md#2.3 服务内传统 MVC 分层；db-design.md#TABLE-01。
 */
@Mapper
public interface SysAccountMapper extends BaseMapper<SysAccount> {
}
