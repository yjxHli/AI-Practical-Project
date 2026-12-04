package com.xjy.user.config;

import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * XXL-Job 接入骨架：注册调度执行器；具体 Job（如审计 90 天清理）见 job 包。
 * Implements: plan.md#1.4 AD-05、plan.md#4.4 定时任务清单。
 */
@Configuration
public class XxlJobConfig {

    @Bean
    public XxlJobSpringExecutor xxlJobExecutor(
            @Value("${xxl.job.admin.addresses:http://localhost:8080/xxl-job-admin}") String adminAddresses,
            @Value("${xxl.job.access-token:}") String accessToken,
            @Value("${xxl.job.executor.appname:user-service}") String appName,
            @Value("${xxl.job.executor.port:9997}") int port) {
        XxlJobSpringExecutor executor = new XxlJobSpringExecutor();
        executor.setAdminAddresses(adminAddresses);
        executor.setAccessToken(accessToken);
        executor.setAppname(appName);
        executor.setPort(port);
        return executor;
    }
}
