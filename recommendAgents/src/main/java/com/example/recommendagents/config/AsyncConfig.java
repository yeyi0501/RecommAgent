package com.example.recommendagents.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableAsync
public class AsyncConfig {

    @Value("${task.pool.core-size:10}")
    private int corePoolSize;

    @Value("${task.pool.max-size:20}")
    private int maxPoolSize;

    // 创建AI任务日志记录专门的异步线程池
    @Bean("aiTaskExecutor")
    public Executor aiTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        // 核心线程数：根据并发需求设定，IO密集型可以设大一点
        executor.setCorePoolSize(corePoolSize);
        // 最大线程数 20
        executor.setMaxPoolSize(maxPoolSize);
        // 队列大小
        executor.setQueueCapacity(500);
        // 线程名前缀
        executor.setThreadNamePrefix("AI-Async-");
        // 拒绝策略：由调用线程处理（防丢任务）
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());

        executor.initialize();
        return executor;
    }
}