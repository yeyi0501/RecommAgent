package com.example.recommendagents.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    // 从配置文件读取队列名，提供默认值以防配置缺失
    @Value("${task.queue.search:search.task.queue}")
    private String searchQueueName;

    @Value("${task.queue.feedback:feedback.task.queue}")
    private String feedbackQueueName;

    /**
     * 配置 JSON 消息转换器
     */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * 定义搜索任务队列
     * durable = true: 队列持久化，重启 RabbitMQ 后队列依然存在
     */
    @Bean
    public Queue searchQueue() {
        return new Queue(searchQueueName, true);
    }

    /**
     * 定义反馈任务队列
     * 和搜索任务队列解耦，防止AI反馈和搜索任务互相抢占资源
     */
    @Bean
    public Queue feedbackQueue() {
        return new Queue(feedbackQueueName, true);
    }
}