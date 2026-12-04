package com.xjy.data.config;

import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import com.xxl.job.core.handler.annotation.XxlJob;
import com.xjy.data.collect.CollectExecutor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * XXL-Job 接入骨架：注册调度执行器与 data-service 侧 3 类 Job 占位。
 * 超时清理 Job 已由 {@code ImportTimeoutCleanupJob} 提供，此处不再占位。
 * Implements: plan.md#1.4 AD-05、plan.md#4.4 定时任务清单。
 */
@Configuration
public class XxlJobConfig {

    private final CollectExecutor collectExecutor;

    public XxlJobConfig(CollectExecutor collectExecutor) {
        this.collectExecutor = collectExecutor;
    }

    @Bean
    public XxlJobSpringExecutor xxlJobExecutor(
            @Value("${xxl.job.admin.addresses:http://localhost:8080/xxl-job-admin}") String adminAddresses,
            @Value("${xxl.job.access-token:}") String accessToken,
            @Value("${xxl.job.executor.appname:data-service}") String appName,
            @Value("${xxl.job.executor.port:9995}") int port,
            @Value("${xxl.job.executor.address:}") String address) {
        XxlJobSpringExecutor executor = new XxlJobSpringExecutor();
        executor.setAdminAddresses(adminAddresses);
        executor.setAccessToken(accessToken);
        executor.setAppname(appName);
        executor.setPort(port);
        // 容器内管理端需经 host.docker.internal 回调执行器，部署时用 xxl.job.executor.address 覆盖自动探测 IP
        if (address != null && !address.isBlank()) {
            executor.setAddress(address);
        }
        return executor;
    }

    /**
     * 占位：打标失败重试扫描（失败任务重新投递 MQ）。
     */
    @XxlJob("taggingRetryScanJob")
    public void taggingRetryScanJob() {
    }

    /**
     * 占位：大文件分批处理编排与最终一致对账。
     */
    @XxlJob("largeFileOrchestrationJob")
    public void largeFileOrchestrationJob() {
    }

    /**
     * 采集任务定时执行：按任务频率拉取文件→导入链路（spec REQ-75/AC-93）。
     */
    @XxlJob("collectionScheduleJob")
    public void collectionScheduleJob() {
        collectExecutor.executeEnabled();
    }
}
