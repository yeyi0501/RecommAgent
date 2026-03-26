package com.example.recommendagents.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class EmbeddingService {
    private static final Logger logger = LoggerFactory.getLogger(EmbeddingService.class);
    private final EmbeddingModel embeddingModel;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    // 阿里云 Embedding 接口，限制单次 Batch 大小为 10（阿里云本身的限制）
    private static final int API_BATCH_LIMIT = 10;

    /**
     * 构造函数，注入 Qwen Embedding Model
     */
    @Autowired
    public EmbeddingService(@Qualifier("qwenEmbeddingModel") EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    /**
     * 生成文本的向量表示（带缓存优化）
     */
    public List<Double> embed(String text) {
        if (text == null || text.isBlank()) return List.of();

        // Key 设计: CACHE:VECTOR:{MD5}
        String hash = DigestUtils.md5DigestAsHex(text.trim().getBytes(StandardCharsets.UTF_8));
        String key = "CACHE:VECTOR:" + hash;

        // 1. 查缓存
        @SuppressWarnings("unchecked")
        List<Double> cachedVector = (List<Double>) redisTemplate.opsForValue().get(key);
        if (cachedVector != null) {
            return cachedVector;
        }

        // 2. 调用 API
        List<Double> vector = embeddingModel.embed(text);

        // 3. 写缓存 (7天)
        if (vector != null && !vector.isEmpty()) {
            redisTemplate.opsForValue().set(key, vector, Duration.ofDays(7));
        }
        return vector;
    }

    /**
     * 批量生成文本的向量表示（带缓存优化 + 自动切片）
     */
    public List<List<Double>> embedBatch(List<String> texts) {
        if (texts == null || texts.isEmpty()) return List.of();

        List<List<Double>> resultList = new ArrayList<>(Collections.nCopies(texts.size(), null));
        List<String> missingTexts = new ArrayList<>();
        List<Integer> missingIndices = new ArrayList<>();

        // 1. 先遍历查缓存
        for (int i = 0; i < texts.size(); i++) {
            String text = texts.get(i);
            // 简单的防空保护
            if (text == null || text.isBlank()) {
                resultList.set(i, new ArrayList<>());
                continue;
            }

            String hash = DigestUtils.md5DigestAsHex(text.trim().getBytes(StandardCharsets.UTF_8));
            String key = "CACHE:VECTOR:" + hash;
            try {
                @SuppressWarnings("unchecked")
                List<Double> cached = (List<Double>) redisTemplate.opsForValue().get(key);
                if (cached != null) {
                    resultList.set(i, cached);
                } else {
                    missingTexts.add(text);
                    missingIndices.add(i);
                }
            } catch (Exception e) {
                // Redis 异常时不阻断，视为未命中
                missingTexts.add(text);
                missingIndices.add(i);
            }
        }

        // 2. 批量调用 API (分批处理)
        if (!missingTexts.isEmpty()) {
            logger.info(">>> [Embedding] 需向量化 {} 条数据，正在分批调用...", missingTexts.size());

            // 步长循环
            for (int i = 0; i < missingTexts.size(); i += API_BATCH_LIMIT) {
                int end = Math.min(i + API_BATCH_LIMIT, missingTexts.size());

                List<String> batchTexts = missingTexts.subList(i, end);
                List<Integer> batchIndices = missingIndices.subList(i, end);

                try {
                    EmbeddingRequest request = new EmbeddingRequest(batchTexts, null);
                    EmbeddingResponse response = embeddingModel.call(request);

                    List<List<Double>> apiVectors = response.getResults().stream()
                            .map(r -> r.getOutput())
                            .collect(Collectors.toList());

                    // 回填结果并写入缓存
                    for (int j = 0; j < batchTexts.size(); j++) {
                        List<Double> vec = apiVectors.get(j);
                        int originalIdx = batchIndices.get(j);

                        // 填入最终结果列表
                        resultList.set(originalIdx, vec);

                        // 异步写入缓存（防止阻塞主流程，也可以同步写）
                        String hash = DigestUtils.md5DigestAsHex(batchTexts.get(j).trim().getBytes(StandardCharsets.UTF_8));
                        redisTemplate.opsForValue().set("CACHE:VECTOR:" + hash, vec, Duration.ofDays(7));
                    }

                } catch (Exception e) {
                    logger.error(">>> [Embedding] 批次 {}/{} 调用失败: {}", (i/API_BATCH_LIMIT)+1, (missingTexts.size()/API_BATCH_LIMIT)+1, e.getMessage());
                    // 失败的批次在 resultList 中对应位置将保持为 null，后续由 FilterAgent 降级处理
                }
            }
        }

        return resultList;
    }
}