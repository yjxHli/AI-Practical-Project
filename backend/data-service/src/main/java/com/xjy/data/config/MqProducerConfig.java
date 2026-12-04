package com.xjy.data.config;

import com.xjy.mq.MessagePublisher;
import com.xjy.mq.RocketMqMessagePublisher;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MQ 发送器装配：仅当配置 rocketmq.name-server 时启用（生产经 Nacos/环境变量注入）。
 * data-service 仅用于导入数据版本审计（plan §4.3 例外）与后续打标任务投递。
 * Implements: plan.md#1.4 AD-04；plan.md#4.2 配置与环境。
 */
@Configuration
@ConditionalOnProperty(name = "rocketmq.name-server")
public class MqProducerConfig {

    @Bean(destroyMethod = "shutdown")
    public DefaultMQProducer mqProducer(
            @Value("${rocketmq.name-server}") String nameServer,
            @Value("${rocketmq.producer.group:data-producer}") String producerGroup)
            throws MQClientException {
        DefaultMQProducer producer = new DefaultMQProducer(producerGroup);
        producer.setNamesrvAddr(nameServer);
        producer.start();
        return producer;
    }

    @Bean
    public MessagePublisher messagePublisher(DefaultMQProducer mqProducer) {
        return new RocketMqMessagePublisher(mqProducer);
    }
}
