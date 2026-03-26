package com.example.recommendagents.service;

import com.example.recommendagents.model.DomainModels.SearchItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RagService {

    private static final Logger logger = LoggerFactory.getLogger(RagService.class);

    @Autowired
    private VectorStore vectorStore;

    @Value("${vector.store.path:./vector_store.json}")
    private String vectorStorePath;

    /**
     * 保存数据并立即持久化
     */
    public void saveToVectorDb(List<SearchItem> items) {
        if (items == null || items.isEmpty()) return;

        List<Document> documents = new ArrayList<>();
        for (SearchItem item : items) {
            if (item.getTitle() == null || item.getUrl() == null) continue;

            // 1.构造 Content
            String content = item.getTitle() + " " + (item.getDescription() != null ? item.getDescription() : "");

            // 2.生成唯一 ID (基于 URL)
            // 只要 URL相同，生成的 ID 就相同，VectorStore 会执行 update 而不是 insert
            String uniqueId;
            try {
                uniqueId = UUID.nameUUIDFromBytes(item.getUrl().getBytes(StandardCharsets.UTF_8)).toString();
            } catch (Exception e) {
                // 兜底：如果 URL 为空或生成失败，使用随机 ID
                uniqueId = UUID.randomUUID().toString();
            }

            // 3.构造 Metadata
            Map<String, Object> metadata = Map.of(
                    "title", item.getTitle(),
                    "url", item.getUrl(),
                    "price", item.getPriceOrDuration(),
                    "source", item.getSource(),
                    "description", item.getDescription() != null ? item.getDescription() : "",
                    "timestamp", System.currentTimeMillis()
            );

            // 4. 使用带 ID 的构造函数创建 Document
            Document doc = new Document(uniqueId, content, metadata);
            
            documents.add(doc);
        }

        try {
            vectorStore.add(documents);
            // 手动触发持久化
            persist();
            logger.info(">>> [RAG] 已存入 {} 条数据到向量库", documents.size());
        } catch (Exception e) {
            logger.error(">>> [RAG] 存入向量库失败", e);
        }
    }

    /**
     * 搜索
     */
    public List<SearchItem> searchInVectorDb(String query, int topK, double minScore) {
        try {
            List<Document> results = vectorStore.similaritySearch(
                    SearchRequest.query(query)
                            .withTopK(topK)
                            .withSimilarityThreshold(minScore)
            );

            if (results.isEmpty()) return new ArrayList<>();

            logger.info(">>> [RAG] 向量库命中 {} 条结果", results.size());

            return results.stream().map(doc -> {
                SearchItem item = new SearchItem();
                Map<String, Object> meta = doc.getMetadata();

                item.setTitle((String) meta.getOrDefault("title", "未知标题"));
                item.setUrl((String) meta.getOrDefault("url", "#"));
                item.setDescription((String) meta.getOrDefault("description", ""));
                item.setSource((String) meta.getOrDefault("source", "RAG_Knowledge"));

                Object priceObj = meta.get("price");
                if (priceObj instanceof Number) {
                    item.setPriceOrDuration(((Number) priceObj).doubleValue());
                }

                // 给分
                item.setRelevanceScore(95.0);
                return item;
            }).collect(Collectors.toList());

        } catch (Exception e) {
            logger.error(">>> [RAG] 向量检索失败", e);
            return new ArrayList<>();
        }
    }

    /**
     * 删除并持久化
     */
    public void deleteDocuments(List<String> idList) {
        if (idList != null && !idList.isEmpty()) {
            try {
                vectorStore.delete(idList);
                persist();
                logger.info(">>> [RAG] 已删除 {} 条数据", idList.size());
            } catch (Exception e) {
                logger.error(">>> [RAG] 删除失败", e);
            }
        }
    }

    /**
     * 辅助方法：将内存数据写入磁盘
     */
    private void persist() {
        if (vectorStore instanceof SimpleVectorStore) {
            File file = new File(vectorStorePath);
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
            ((SimpleVectorStore) vectorStore).save(file);
        }
    }

    public VectorStore getStore() {
        return vectorStore;
    }
}