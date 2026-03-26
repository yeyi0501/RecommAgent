package com.example.recommendagents.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class VisionConfig {

    private static final Logger log = LoggerFactory.getLogger(VisionConfig.class);

    @Value("${app.vision.api-key}")
    private String apiKey;

    @Value("${app.vision.base-url}")
    private String baseUrl;

    @Value("${app.vision.model}")
    private String modelName;

    @Value("${app.vision.temperature}")
    private Double temperature;

    /**
     * 定义 Vision ChatModel Bean
     */
    @Bean("visionChatModel")
    public ChatModel visionChatModel() {
        try {
            // 1. 构建 OpenAiApi
            OpenAiApi api = new OpenAiApi(baseUrl, apiKey);

            // 2. 配置 Qwen 模型参数
            OpenAiChatOptions options = OpenAiChatOptions.builder()
                    .withModel(modelName) // 模型名称
                    .withTemperature(temperature.floatValue()) // 温度参数
                    .withMaxTokens(4096) // 最大生成长度
                    .build();

            log.info("成功初始化 Qwen 视觉模型，模型名称：{}", modelName);
            return new OpenAiChatModel(api, options);
        } catch (Exception e) {
            log.error("初始化 Qwen 模型失败", e);
            throw new RuntimeException("Qwen 模型配置失败，请检查 API-KEY 和 base-url 是否正确", e);
        }
    }
}