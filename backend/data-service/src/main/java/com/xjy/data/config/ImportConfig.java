package com.xjy.data.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 导入配置装配：注册导入阈值属性并触发启动期校验。
 * Implements: plan.md#4.2 配置与环境。
 */
@Configuration
@EnableConfigurationProperties(ImportProperties.class)
public class ImportConfig {
}
