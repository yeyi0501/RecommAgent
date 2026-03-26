package com.example.recommendagents.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import java.util.Map;
@Configuration
@ConfigurationProperties(prefix = "agent.config")
@Data
public class AgentProperties {
    private ProfileConfig profile;
    private KeywordConfig keyword;
    private FilterConfig filter;
    private OptimizationConfig optimization;

    @Data
    public static class ProfileConfig {
        private int retryLimit; // = 3
        // ProfileAgent 依赖的 A/B Prompt
        private String promptPathA; // classpath:prompts/profile/gen-a.st
        private String promptPathB; // classpath:prompts/profile/gen-b.st
    }

    @Data
    public static class KeywordConfig {
        private int maxOutputKeywords;
        private Map<Integer, Integer> profileMixRatio;
        // KeywordAgent 依赖的 3 个 Prompt 路径字段
        private String textAnalysisPrompt;
        private String conflictCheckPrompt;
        private String mixingPrompt;
    }

    @Data
    public static class FilterConfig {
        private int targetResultCount;    // 6
        private int cosineCandidateCount; // 12
        private double constraintTolerance; // 0.1 (10%)

        // 爬虫与 Prompt 配置
        private CrawlerConfig crawler;
        private String rankPrompt; // classpath:prompts/filter/rank.st
    }

    @Data
    public static class CrawlerConfig {
        private int dangdangLimit;
        private int bilibiliLimit;
        private int zhihuLimit;
    }

    @Data
    public static class OptimizationConfig {
        private int negativeSampleThreshold; // = 3
        private double weightAdjustmentStep; // = 0.05
        // 相关性分析 Prompt
        private String relevanceAnalysisPrompt; // classpath:prompts/optimization/analyze-relevance.st
    }
}