package com.xjy.ai.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xjy.ai.model.ModelQuota;
import org.apache.ibatis.annotations.Mapper;

/**
 * 模型用量配额 Mapper（model_quota）。
 * Implements: plan.md#2.3 服务内传统 MVC 分层；db-design.md#TABLE-10。
 */
@Mapper
public interface ModelQuotaMapper extends BaseMapper<ModelQuota> {
}
