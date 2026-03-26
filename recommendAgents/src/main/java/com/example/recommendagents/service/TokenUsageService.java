package com.example.recommendagents.service;

import org.springframework.ai.chat.metadata.Usage;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Token 监控服务
 * 负责在一次请求中累加 Token 统计，支持异步线程和 MQ 消费者线程
 */
@Service
public class TokenUsageService {
    // 使用 ThreadLocal 确保每个线程（无论是 Controller、MQ 还是 Async）都有独立的计数器
    private static final ThreadLocal<TokenStats> threadStats = ThreadLocal.withInitial(TokenStats::new);


    public void record(Usage usage) {
        if (usage != null) {
            TokenStats stats = threadStats.get();
            // Spring AI 的 Usage 可能会返回 null，做个防空判断
            if (usage.getPromptTokens() != null) {
                stats.prompt.addAndGet(usage.getPromptTokens());
            }
            if (usage.getGenerationTokens() != null) {
                stats.gen.addAndGet(usage.getGenerationTokens());
            }
        }
    }

    public long getTotalTokens() {
        TokenStats stats = threadStats.get();
        return stats.prompt.get() + stats.gen.get();
    }

    // 在线程结束时调用，防止线程池污染
    public void clear() {
        threadStats.remove();
    }

    // 内部类保存状态
    private static class TokenStats {
        final AtomicLong prompt = new AtomicLong(0);
        final AtomicLong gen = new AtomicLong(0);
    }
}