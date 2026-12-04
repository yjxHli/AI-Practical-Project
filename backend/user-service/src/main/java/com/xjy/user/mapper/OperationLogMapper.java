package com.xjy.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xjy.user.model.OperationLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 操作日志 Mapper（operation_log）。
 * Implements: plan.md#2.3 服务内传统 MVC 分层；db-design.md#TABLE-06。
 */
@Mapper
public interface OperationLogMapper extends BaseMapper<OperationLog> {
}
