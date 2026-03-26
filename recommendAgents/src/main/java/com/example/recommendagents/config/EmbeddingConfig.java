package com.example.recommendagents.config;

import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EmbeddingConfig {

    // 复用 Vision Config 中的 Qwen 配置
    @Value("${app.vision.api-key}")
    private String apiKey;

    @Value("${app.vision.base-url}")
    private String baseUrl;

    @Value("${app.embedding.model:text-embedding-v4}")
    private String modelName;

    /**
     * 定义一个名为 "qwenEmbeddingModel" 的 Bean
     * 专门用于调用阿里云的 Embedding 服务
     */
    @Bean("qwenEmbeddingModel")
    public EmbeddingModel qwenEmbeddingModel() {
        // 1. 创建指向 Qwen 兼容接口的 API Client
        OpenAiApi api = new OpenAiApi(baseUrl, apiKey);

        // 2. 配置模型参数
        OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                .withModel(modelName)
                .build();

        // 3. 返回 EmbeddingModel 实例
        return new OpenAiEmbeddingModel(api, MetadataMode.EMBED, options);
    }
}