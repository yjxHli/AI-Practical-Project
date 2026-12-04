package com.xjy.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xjy.user.model.Approval;
import org.apache.ibatis.annotations.Mapper;

/**
 * 关键操作复核单 Mapper（key_operation_approval）。
 * Implements: plan.md#2.3 服务内传统 MVC 分层；db-design.md#TABLE-05A。
 */
@Mapper
public interface ApprovalMapper extends BaseMapper<Approval> {
}
