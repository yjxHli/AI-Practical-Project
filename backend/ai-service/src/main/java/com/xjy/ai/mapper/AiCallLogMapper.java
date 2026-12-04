package com.xjy.ai.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xjy.ai.model.AiCallLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 调用诊断 Mapper（ai_call_log）。
 * Implements: plan.md#2.3 服务内传统 MVC 分层；db-design.md#TABLE-11。
 */
@Mapper
public interface AiCallLogMapper extends BaseMapper<AiCallLog> {
}
