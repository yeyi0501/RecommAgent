package com.example.recommendagents.agent;

import com.example.recommendagents.config.AgentProperties;
import com.example.recommendagents.model.DomainModels.*;
import com.example.recommendagents.service.AgentLogService;
import com.example.recommendagents.service.PromptLoader;
import com.example.recommendagents.service.TokenUsageService;
import com.example.recommendagents.service.UserProfileService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class OptimizationAgent {
    private static final Logger logger = LoggerFactory.getLogger(OptimizationAgent.class);

    // 定义低权重阈值
    private static final double LOW_WEIGHT_THRESHOLD = 0.4;

    @Autowired
    private AgentProperties properties;
    @Autowired private UserProfileService profileService;

    @Autowired
    private ProfileAgent profileAgent; // 用于通知profileAgent进行负样本修正
    @Autowired private ResourceLoader resourceLoader;
    @Autowired private PromptLoader promptLoader;
    @Autowired private TokenUsageService tokenService;
    @Autowired private AgentLogService logService;

    @Autowired
    @Qualifier("openAiChatModel")
    private ChatModel chatModel; // 使用文本模型进行分析


    /**
     * 处理用户反馈 (入口)
     * 触发条件：Listener 监听到 MQ 消息后调用
     */
    public void processFeedback(Long userId, List<SearchItem> likedItems, List<SearchItem> dislikedItems) {
        // 读画像 (走缓存)
        UserProfile profile = profileService.getProfile(userId);
        if (profile == null) return;

        // --- 聚合所有关键词供分析 ---
        List<String> profileKeywords = new ArrayList<>();
        if (profile.getCommonKeywords() != null) profileKeywords.addAll(profile.getCommonKeywords().keySet());
        if (profile.getEcommerceKeywords() != null) profileKeywords.addAll(profile.getEcommerceKeywords().keySet());
        if (profile.getVideoKeywords() != null) profileKeywords.addAll(profile.getVideoKeywords().keySet());
        if (profile.getArticleKeywords() != null) profileKeywords.addAll(profile.getArticleKeywords().keySet());

        if (profileKeywords.isEmpty()) return;

        // 对用户画像一次调整多少的权重（配置文件中的参数，默认0.05）
        double step = properties.getOptimization().getWeightAdjustmentStep();
        // 用于统计负样本数量：Map<画像关键词, 出现次数>
        Map<String, Integer> negativeCounter = new ConcurrentHashMap<>();
        // 用于收集需要被替换的关键词
        Set<String> keywordsToReplace = new HashSet<>();

        boolean hasAdjusted = false;

        // 1. 处理点赞 (Positive Feedback) -> 提高权重
        if (likedItems != null) {
            for (SearchItem item : likedItems) {
                String relatedKeyword = analyzeRelevance(userId, item.getTitle(), profileKeywords); // 分析这条结果和用户画像那个关键词最相关，只调整最相关的那个关键词的权重
                if (relatedKeyword != null) {
                    if (adjustWeightInMaps(profile, relatedKeyword, step)) {
                        logger.info(">>> [Optimization] 点赞: '{}' 命中 '{}', 权重提升", item.getTitle(), relatedKeyword);
                    }
                }
            }
        }

        // 2. 处理点踩 (Negative Feedback) -> 降低权重 + 统计负样本
        if (dislikedItems != null) {
            for (SearchItem item : dislikedItems) {
                String relatedKeyword = analyzeRelevance(userId, item.getTitle(), profileKeywords); // 分析这条结果和用户画像那个关键词最相关，只调整最相关的那个关键词的权重
                if (relatedKeyword != null) {
                    if (adjustWeightInMaps(profile, relatedKeyword, -step)) {

                        // 获取新权重的逻辑适配
                        double newWeight = getWeightFromMaps(profile, relatedKeyword);

                        logger.info(">>> [Optimization] 点踩: '{}' 命中 '{}' -> NewWeight: {}",
                                item.getTitle(), relatedKeyword, String.format("%.2f", newWeight));

                        // 检查阈值，判断是否低于0.4，低于就要触发画像的自纠正
                        if (newWeight < LOW_WEIGHT_THRESHOLD) {
                            logger.info(">>> [Optimization] 关键词 '{}' 权重 ({}) 低于阈值 {}, 标记为待替换",
                                    relatedKeyword, newWeight, LOW_WEIGHT_THRESHOLD);
                            keywordsToReplace.add(relatedKeyword);

                            hasAdjusted = true;
                        }

                        // 计数负样本（如果负样本超过阈值，就要触发画像修正了）
                        negativeCounter.merge(relatedKeyword, 1, Integer::sum);
                    }
                }
            }
        }

        // 保存并刷新缓存 (Write-Through)
        // Service 内部会先 保存 DB，再 删除 Redis
        int maxRetries = 3; // 最大重试次数
        int retryCount = 0;
        boolean saveSuccess = false;
        Exception lastException = null;

        while (retryCount < maxRetries) {
            try {
                profileService.saveProfile(profile);
                saveSuccess = true;
                logger.info("用户画像权重调整后保存成功，userId: {}", userId);
                break;
            } catch (Exception e) {
                lastException = e;
                retryCount++;
                logger.error("用户画像保存失败，正在重试 {}/{}，userId: {}", retryCount, maxRetries, userId, e);

                if (retryCount < maxRetries) {
                    try {
                        // 指数退避策略：0.5s, 1s, 2s...
                        Thread.sleep(500L * (long) Math.pow(2, retryCount));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }

        if (!saveSuccess) {
            logger.error("用户画像保存多次失败，已达最大重试次数 {}，userId: {}", maxRetries, userId, lastException);
            // 触发告警机制（示例：调用告警服务）
            // alertService.sendAlert("PROFILE_SAVE_FAILED", userId, lastException);
            throw new RuntimeException("PROFILE_SAVE_FAILED_AFTER_RETRIES", lastException);
        }


        // 3.1 关键词阈值过低触发 ProfileAgent 进行替换
        if(hasAdjusted){
            for (String badKeyword : keywordsToReplace) {
                try {
                    logger.warn(">>> [Optimization] 关键词 '{}' 阈值 {} 低于 0.4，触发调整替换", badKeyword, getWeightFromMaps(profile, badKeyword));
                    // 该方法内部会重置新关键词权重为初始值1.0
                    profileAgent.replaceLowWeightKeyword(userId, badKeyword);
                } catch (Exception e) {
                    logger.error("关键词 '{}' 替换失败", badKeyword, e);
                    // 继续处理下一个关键词
                }
            }
        }

        // 3.2 负样本数量超标触发 ProfileAgent 进行替换
        // 规则：若超过一半（如 >= 3）的点踩结果的第一画像关键词为同一个词
        int threshold = properties.getOptimization().getNegativeSampleThreshold();

        for (Map.Entry<String, Integer> entry : negativeCounter.entrySet()) {
            if (entry.getValue() >= threshold) {
                String badKeyword = entry.getKey();
                try {
                    logger.warn(">>> [Optimization] 判定关键词 '{}' 为负样本 (此轮点踩 {} 次)", badKeyword, entry.getValue());

                    // Agent协作：通知 ProfileAgent 删除并重生成
                    // 该方法内部会结合画像+负样本重新生成一个替换词
                    profileAgent.refineByNegative(userId, badKeyword);
                } catch (Exception e) {
                    logger.error("关键词 '{}' 负样本修正失败", badKeyword, e);
                }
                // 一次只处理最严重的一个即可，避免画像过度震荡
                break;
            }
        }
    }


    /**
     * 工具：调用 LLM 分析 Item 与 Keyword 的相关性
     */
    private String analyzeRelevance(Long userId, String itemTitle, List<String> keywords) {
        long start = System.currentTimeMillis();
        try {
            PromptTemplate template = promptLoader.load(properties.getOptimization().getRelevanceAnalysisPrompt());
            Prompt prompt = template.create(Map.of(
                    "item_title", itemTitle,
                    "profile_keywords", String.join(", ", keywords)
            ));

            ChatResponse response = chatModel.call(prompt);
            long tokens = response.getMetadata().getUsage().getTotalTokens();
            tokenService.record(response.getMetadata().getUsage());

            String result = response.getResult().getOutput().getContent().trim();

            // 清理结果 (去掉标点)
            result = result.replace("\"", "").replace("。", "");

            logService.logAction(userId, "OPT-" + System.currentTimeMillis(), "OptimizationAgent:Relevance",
                    "Title: " + itemTitle + " | Result: " + result,
                    System.currentTimeMillis() - start, tokens);

            if ("NONE".equalsIgnoreCase(result) || !keywords.contains(result)) {
                return null;
            }
            return result;

        } catch (Exception e) {
            logger.error("相关性分析失败", e);
            return null; // 降级：不调整
        }
    }

    // --- 辅助方法：在多个Map中查找并更新权重 ---
    private boolean adjustWeightInMaps(UserProfile profile, String key, double delta) {
        if (adjustIfPresent(profile.getCommonKeywords(), key, delta)) return true;
        if (adjustIfPresent(profile.getEcommerceKeywords(), key, delta)) return true;
        if (adjustIfPresent(profile.getVideoKeywords(), key, delta)) return true;
        if (adjustIfPresent(profile.getArticleKeywords(), key, delta)) return true;
        return false;
    }

    // --- 辅助方法：更新单个Map ---
    private boolean adjustIfPresent(Map<String, Double> map, String key, double delta) {
        if (map != null && map.containsKey(key)) {
            adjustWeight(map, key, delta);
            return true;
        }
        return false;
    }

    // --- 辅助方法：获取当前权重 ---
    private double getWeightFromMaps(UserProfile profile, String key) {
        if (profile.getCommonKeywords() != null && profile.getCommonKeywords().containsKey(key)) return profile.getCommonKeywords().get(key);
        if (profile.getEcommerceKeywords() != null && profile.getEcommerceKeywords().containsKey(key)) return profile.getEcommerceKeywords().get(key);
        if (profile.getVideoKeywords() != null && profile.getVideoKeywords().containsKey(key)) return profile.getVideoKeywords().get(key);
        if (profile.getArticleKeywords() != null && profile.getArticleKeywords().containsKey(key)) return profile.getArticleKeywords().get(key);
        return 0.0;
    }


    private void adjustWeight(Map<String, Double> weights, String key, double delta) {
        double current = weights.getOrDefault(key, 1.0);
        double createNew = current + delta;
        // 限制权重范围 [0.1, 5.0]
        createNew = Math.max(0.1, Math.min(5.0, createNew));
        weights.put(key, createNew);
    }
}