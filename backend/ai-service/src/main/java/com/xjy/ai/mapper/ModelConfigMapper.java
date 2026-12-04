package com.xjy.ai.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xjy.ai.model.ModelConfig;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 大模型配置 Mapper（model_config）。
 * Implements: plan.md#2.3 服务内传统 MVC 分层；db-design.md#TABLE-08。
 */
@Mapper
public interface ModelConfigMapper extends BaseMapper<ModelConfig> {
}
