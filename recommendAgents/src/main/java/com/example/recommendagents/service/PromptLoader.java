package com.example.recommendagents.service;

import com.example.recommendagents.config.AgentProperties;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.annotation.PostConstruct;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在应用启动时（主线程）预加载并缓存所有 Prompt 模板。
 *
 * 根因：ProfileAgent 使用 CompletableFuture.supplyAsync() 在 ForkJoinPool 线程中运行，
 * 该线程的 ClassLoader 不是 Spring Boot 的 LaunchedURLClassLoader，
 * 导致无法访问 jar 包内 BOOT-INF/classes/ 下的资源文件。
 *
 * 解决：在主线程（@PostConstruct）中预加载所有 .st 模板到内存缓存，
 * 后续任何线程调用 load() 都直接从缓存获取字符串，不再依赖 ClassLoader。
 */
@Component
public class PromptLoader {

    private static final Logger logger = LoggerFactory.getLogger(PromptLoader.class);
    private final ResourceLoader resourceLoader;
    private final AgentProperties properties;
    private final ConcurrentHashMap<String, String> cache = new ConcurrentHashMap<>();

    public PromptLoader(ResourceLoader resourceLoader, AgentProperties properties) {
        this.resourceLoader = resourceLoader;
        this.properties = properties;
    }

    /**
     * 应用启动时在主线程中预加载所有 prompt 模板
     */
    @PostConstruct
    public void preload() {
        logger.info(">>> [PromptLoader] 开始预加载所有 Prompt 模板...");
        // Profile prompts
        loadAsString(properties.getProfile().getPromptPathA());
        loadAsString(properties.getProfile().getPromptPathB());
        loadAsString("classpath:prompts/profile/refine.st");
        // Keyword prompts
        loadAsString(properties.getKeyword().getTextAnalysisPrompt());
        loadAsString(properties.getKeyword().getConflictCheckPrompt());
        loadAsString(properties.getKeyword().getMixingPrompt());
        // Filter prompt
        loadAsString(properties.getFilter().getRankPrompt());
        // Optimization prompt
        loadAsString(properties.getOptimization().getRelevanceAnalysisPrompt());
        logger.info(">>> [PromptLoader] 预加载完成，共缓存 {} 个模板", cache.size());
    }

    public String loadAsString(String path) {
        return cache.computeIfAbsent(path, p -> {
            try {
                Resource resource = resourceLoader.getResource(p);
                try (Reader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
                    StringBuilder sb = new StringBuilder();
                    char[] buf = new char[1024];
                    int len;
                    while ((len = reader.read(buf)) != -1) sb.append(buf, 0, len);
                    logger.info(">>> [PromptLoader] Cached: {}", p);
                    return sb.toString();
                }
            } catch (Exception e) {
                throw new RuntimeException("Failed to load prompt: " + p, e);
            }
        });
    }

    /**
     * 返回 PromptTemplate（从缓存的字符串创建，线程安全）
     */
    public PromptTemplate load(String path) {
        return new PromptTemplate(loadAsString(path));
    }
}
