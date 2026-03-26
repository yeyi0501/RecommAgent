package com.example.recommendagents.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;

import java.io.File;

/**
 * 向量数据库配置
 * SimpleVectorStore (内存 + 本地JSON文件持久化)
 */
@Configuration
public class VectorStoreConfig {

    private static final Logger logger = LoggerFactory.getLogger(VectorStoreConfig.class);

    @Value("${vector.store.path:./vector_store.json}")
    private String vectorStorePath;

    @Bean
    public VectorStore vectorStore(@Qualifier("qwenEmbeddingModel") EmbeddingModel embeddingModel) {
        // SimpleVectorStore 是基于内存的，但支持 save/load 到文件
        SimpleVectorStore simpleVectorStore = new SimpleVectorStore(embeddingModel);

        File file = new File(vectorStorePath);
        if (file.exists()) {
            try {
                // 启动时加载数据
                simpleVectorStore.load(new FileSystemResource(file));
                logger.info(">>> [VectorStore] 已加载本地向量库: {}, 当前条目数: ???", file.getAbsolutePath());
            } catch (Exception e) {
                logger.error(">>> [VectorStore] 加载本地向量库失败", e);
            }
        } else {
            logger.info(">>> [VectorStore] 本地向量库不存在，将在首次保存时创建: {}", file.getAbsolutePath());
        }

        return simpleVectorStore;
    }
}