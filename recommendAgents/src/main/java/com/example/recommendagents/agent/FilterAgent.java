package com.example.recommendagents.agent;

import com.example.recommendagents.config.AgentProperties;
import com.example.recommendagents.model.DomainModels.*;
import com.example.recommendagents.service.AgentLogService;
import com.example.recommendagents.service.EmbeddingService;
import com.example.recommendagents.service.PromptLoader;
import com.example.recommendagents.service.RagService;
import com.example.recommendagents.service.tool.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ResourceLoader;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class FilterAgent {

    private static final Logger logger = LoggerFactory.getLogger(FilterAgent.class); //控制台打印日志，方便调试

    @Autowired private AgentProperties properties;
    @Autowired private RedisTemplate<String, Object> redisTemplate; // Redis 缓存
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ResourceLoader resourceLoader;
    @Autowired private PromptLoader promptLoader;
    @Autowired private AgentLogService logService;  // Agent行为日志

    //注入 RAG 服务
    @Autowired private RagService ragService;

    @Autowired @Qualifier("openAiChatModel") private ChatModel deepSeekModel; // deepseek模型

    // 读取配置的 RAG 阈值
    @Value("${agent.config.filter.rag-min-score:0.4}")
    private double ragMinScore;

    // 直接注入具体工具，以便精准调度
    @Autowired private DangdangCommodityTool dangdangTool; // 替换原 Suning 工具
    @Autowired private ZhihuSearchTool zhihuTool;    // 新增知乎工具
    @Autowired private BilibiliVideoTool bilibiliTool; //b站爬虫工具
    @Autowired private CosineSimilarityTool cosineTool; // 计算余弦相似度的数学工具
    @Autowired private EmbeddingService embeddingService; // 文本向量化的第三方服务

    /**
     * 核心执行入口
     * 升级为 RAG 优先搜索策略
     */
    public List<SearchItem> execute(String taskId, Long userId, List<String> keywords, String type) {
        // 1. 获取约束 (来自 KeywordAgent)
        String key = "CTX:CONSTRAINT:" + taskId;
        SearchConstraints constraints = (SearchConstraints) redisTemplate.opsForValue().get(key);
        boolean hasConstraint = (constraints != null && constraints.isHasConstraint());

        String queryText = String.join(" ", keywords);
        int targetCount = properties.getFilter().getTargetResultCount(); // 6

        // STEP 1: 优先查询向量数据库 (RAG)
        logger.info(">>> [Filter] Step 1: 尝试从向量知识库检索 (Query: {}, Type: {})", queryText, type);
        // 搜索 4倍 数量以供过滤（因为后续要按 source 过滤，需要更多候选）
        List<SearchItem> ragItems = ragService.searchInVectorDb(queryText, targetCount * 4, ragMinScore);

        // 按搜索类型过滤 RAG 结果：只保留与当前类型匹配的来源
        String expectedSource = getExpectedSource(type);
        if (expectedSource != null && !ragItems.isEmpty()) {
            ragItems = ragItems.stream()
                    .filter(item -> expectedSource.equalsIgnoreCase(item.getSource()))
                    .collect(Collectors.toList());
            logger.info(">>> [Filter] RAG 结果按来源 [{}] 过滤后剩余: {} 条", expectedSource, ragItems.size());
        }

        // 对 RAG 结果进行约束过滤 (如果有约束)
        if (hasConstraint && !ragItems.isEmpty()) {
            ragItems = applyConstraintFilter(ragItems, constraints);
        }

        // 判断 RAG 结果是否足够
        if (ragItems.size() >= targetCount) {
            logger.info(">>> [Filter] 向量库命中足够结果 ({}/{})，直接返回", ragItems.size(), targetCount);
            logService.logAction(userId, taskId, "FilterAgent:RAG_HIT", "Count: " + ragItems.size(), 0, 0);
            return ragItems.stream().limit(targetCount).collect(Collectors.toList());
        }

        // STEP 2: 结果不足，回退到实时爬取
        logger.info(">>> [Filter] 向量库结果不足 ({}/{})，触发实时爬取...", ragItems.size(), targetCount);

        List<SearchItem> crawledItems;
        if (hasConstraint) {
            crawledItems = processWithConstraints(userId, taskId, keywords, type, constraints, true);
        } else {
            crawledItems = processWithoutConstraints(userId, taskId, keywords, type, true);
        }

        // 合并结果：RAG 在前，爬虫在后，去重
        List<SearchItem> finalResults = new ArrayList<>(ragItems);
        Set<String> existingUrls = ragItems.stream().map(SearchItem::getUrl).collect(Collectors.toSet());
        for (SearchItem item : crawledItems) {
            if (!existingUrls.contains(item.getUrl())) {
                finalResults.add(item);
                existingUrls.add(item.getUrl());
            }
        }

        return finalResults.stream().limit(targetCount).collect(Collectors.toList());
    }



    /**
     * 强制兜底入口，保证最少也要返回6条结果给前端展示
     */
    public List<SearchItem> executeForceFallback(Long userId, String taskId, List<String> keywords, String type) {
        logger.info(">>> [Filter] 触发强制兜底模式：忽略 LLM 精排，仅使用 Cosine 排序");
        List<SearchItem> rawItems = callCrawler(type, keywords);
        // 兜底模式下，也要把原始爬取结果入库
        if (!rawItems.isEmpty()) {
            logger.info(">>> [Filter] (兜底) 将 {} 条原始数据入库", rawItems.size());
            ragService.saveToVectorDb(rawItems);
        }

        if (rawItems.isEmpty()) return new ArrayList<>();

        calculateCosineRelevance(rawItems, keywords);

        int target = properties.getFilter().getTargetResultCount(); // 6
        List<SearchItem> finalResult = rawItems.stream()
                .sorted(Comparator.comparingDouble(SearchItem::getRelevanceScore).reversed())
                .limit(target)
                .collect(Collectors.toList());

        logService.logAction(userId, taskId, "FilterAgent:ForceFallback",
                "Keywords: " + keywords + " | ResultCount: " + finalResult.size(), 0, 0);

        return finalResult;
    }



    // =================================================================
    // 分支 1: 有约束条件 (Constraint Mode)
    // =================================================================
    private List<SearchItem> processWithConstraints(Long userId, String taskId, List<String> keywords, String type, SearchConstraints constraints, boolean allowRetry) {
        // 第一次搜索
        List<SearchItem> rawItems = callCrawler(type, keywords);

        // 爬虫一回来，立马把所有原始数据入库
        if (!rawItems.isEmpty()) {
            logger.info(">>> [Filter] (有约束) 将 {} 条原始数据入库", rawItems.size());
            ragService.saveToVectorDb(rawItems);
        }

        // 第一步：按约束剔除
        List<SearchItem> filtered = applyConstraintFilter(rawItems, constraints);

        // 第二步：检查数量
        int target = properties.getFilter().getTargetResultCount();
        if (filtered.size() < target) {
            if(allowRetry && keywords.size() > 1){
                // 数量不足 -> 触发降级重试 (删除后一半关键词)
                logger.info(">>> 结果不足 ({}/{})，触发减少关键词重试...", filtered.size(), target);

               return processWithConstraints(userId, taskId, reduceKeywords(keywords),type, constraints, false);
            }
            return new ArrayList<>();
        }

        // 调用余弦相似度工具计算得分
        calculateCosineRelevance(filtered, keywords);

        // 筛选得分最高的12条
        int candidateLimit = properties.getFilter().getCosineCandidateCount();
        List<SearchItem> topCandidates;
        if(filtered.size() > candidateLimit){
            topCandidates = filtered.stream()
                    .sorted(Comparator.comparingDouble(SearchItem::getRelevanceScore).reversed())
                    .limit(candidateLimit)
                    .collect(Collectors.toList());
        }else{
            topCandidates = filtered;
        }

        // 精排Top6
        List<SearchItem> llmResult = llmFinalRank(userId, taskId, topCandidates, keywords, type);

        // 如果llm认为所有结果都不相关
        if(llmResult.isEmpty() && allowRetry && keywords.size() > 1){
            logger.warn(">>> [Filter] LLM 判定结果均不相关，触发内部减词重试机制...");
            List<String> reducedKeywords = reduceKeywords(keywords);
            // 记录这次失败的尝试
            logService.logAction(userId, taskId, "FilterAgent:Retry",
                    "Reason: LLM rejected all. NewKeywords: " + reducedKeywords, 0, 0);

            return processWithConstraints(userId, taskId, reducedKeywords, type, constraints, false); // false 防止无限递归
        }

        return llmResult;
    }

    private List<String> reduceKeywords(List<String> original) {
        if (original.size() <= 1) return new ArrayList<>();
        // 关键词减半
        int keepCount = original.size() / 2;
        return original.subList(0, keepCount);
    }

    private List<SearchItem> applyConstraintFilter(List<SearchItem> items, SearchConstraints c) {
        double tolerance = properties.getFilter().getConstraintTolerance(); // 价格/时长的容差
        return items.stream().filter(item -> {
            double val = item.getPriceOrDuration();
            if (val <= 0) return false; // 数据无效直接剔除

            // 容差逻辑: min * 0.9 <= val <= max * 1.1
            boolean minPass = (c.getMinPrice() == null && c.getMinDuration() == null) ||
                    val >= (c.getMinPrice() != null ? c.getMinPrice() : c.getMinDuration()) * (1 - tolerance);

            boolean maxPass = (c.getMaxPrice() == null && c.getMaxDuration() == null) ||
                    val <= (c.getMaxPrice() != null ? c.getMaxPrice() : c.getMaxDuration()) * (1 + tolerance);

            return minPass && maxPass;
        }).collect(Collectors.toList());
    }



    // =================================================================
    // 分支 2: 无约束条件 (No-Constraint Mode)
    // =================================================================
    private List<SearchItem> processWithoutConstraints(Long userId, String taskId, List<String> keywords, String type, boolean allowRetry) {
        // 搜索（内部包含 Bing 兜底）
        List<SearchItem> rawItems = callCrawler(type, keywords);

        // 爬虫一回来，立马把所有原始数据入库 (包含未精排的)
        if (!rawItems.isEmpty()) {
            logger.info(">>> [Filter] (无约束) 将 {} 条原始数据入库", rawItems.size());
            ragService.saveToVectorDb(rawItems);
        }

        int target = properties.getFilter().getTargetResultCount(); // 6

        if (rawItems.size() < target) {
            if (allowRetry && keywords.size() > 1) {
                logger.info(">>> [Filter] 爬虫结果为空，尝试减少关键词重试...");
                // 递归调用：减词后会再次进入 callCrawler，再次尝试
                return processWithoutConstraints(userId, taskId, reduceKeywords(keywords), type, false);
            }
            return new ArrayList<>();
        }

        // 第一步：调用余弦相似度工具计算得分
        calculateCosineRelevance(rawItems, keywords);

        // 第二步：筛选得分最高的 12 条
        int candidateLimit = properties.getFilter().getCosineCandidateCount();
        List<SearchItem> topCandidates = rawItems.stream()
                .sorted(Comparator.comparingDouble(SearchItem::getRelevanceScore).reversed())
                .limit(candidateLimit)
                .collect(Collectors.toList());

        // 第三步：LLM 最终精排 Top 6
        List<SearchItem> llmResult =  llmFinalRank(userId, taskId, topCandidates, keywords, type);

        // [反思策略] 如果 LLM 认为所有结果都不相关 (结果数少于规定的阈值6条)
        // 允许重试，且关键词可以减少 -> 递归调用自己，尝试减词逻辑
        if (llmResult.isEmpty() && allowRetry && keywords.size() > 1) {
            logger.warn(">>> [Filter] LLM 判定结果均不相关，触发内部减词重试机制...");
            List<String> reducedKeywords = reduceKeywords(keywords);

            // 记录这次失败的尝试
            logService.logAction(userId, taskId, "FilterAgent:Retry",
                    "Reason: LLM rejected all. NewKeywords: " + reducedKeywords, 0, 0);

            return processWithoutConstraints(userId, taskId, reducedKeywords, type, false); // false 防止无限递归
        }

        return llmResult;
    }

    /**
     * 使用 Embedding + Cosine Similarity 计算相关性
     */
    private void calculateCosineRelevance(List<SearchItem> items, List<String> keywords) {
        if (items.isEmpty()) return;

        try {
            // 1. 构造目标文本 (将关键词列表合并，前面的权重在语义上通常更重要，但在向量中是平铺的)
            // 为了强化“需求词”的权重，可以将前面的词重复拼接一次，或者依赖 Embedding 模型的注意力机制，这里先不做处理了
            //TODO：替换“”为核心关键词
            String targetText = String.join(" ", keywords);

            // 2. 获取目标向量
            List<Double> targetVector = embeddingService.embed(targetText);

            // 3. 批量获取候选标题向量 (注意：如果 items 很多，需要分批处理，避免 Token 溢出)
            // 这里为了简单，假设 items 数量在 30 以内 (爬虫限制)
            List<String> titles = items.stream().map(SearchItem::getTitle).collect(Collectors.toList());
            List<List<Double>> titleVectors = embeddingService.embedBatch(titles);

            // 4. 计算每一项的余弦相似度
            for (int i = 0; i < items.size(); i++) {
                double score = cosineTool.calculate(targetVector, titleVectors.get(i));
                // 将 0-1 的小数转换为 0-100 的分数，方便统一处理
                items.get(i).setRelevanceScore(score * 100.0);
            }

            logger.info(">>> [Cosine] 完成 {} 条数据的向量相似度计算", items.size());

        } catch (Exception e) {
            logger.error("向量计算失败，回退到简单匹配", e);
            fallbackCalculateRelevance(items, keywords);
        }
    }

    // 兜底策略：如果 Embedding API 挂了，回退到关键词匹配（确保搜索到的结果标题里带有我们检索用的关键词）
    private void fallbackCalculateRelevance(List<SearchItem> items, List<String> keywords) {
        int size = keywords.size();
        for (SearchItem item : items) {
            double score = 0.0;
            String title = item.getTitle().toLowerCase();
            for (int i = 0; i < size; i++) {
                if (title.contains(keywords.get(i).toLowerCase())) {
                    score += (size - i) * 10.0;
                }
            }
            item.setRelevanceScore(score);
        }
    }

    private List<SearchItem> llmFinalRank(Long userId, String taskId, List<SearchItem> candidates, List<String> keywords, String type) {
        int target = properties.getFilter().getTargetResultCount();

        // 如果输入的候选本身就少于目标值（说明爬虫也没爬到多少），直接返回，不做 LLM 过滤了
        // 因为再过滤就更少了，且前面已经在 processWithoutConstraints 尝试过重试了，没必要再反复重试
        if (candidates.size() <= target) return candidates;

        logger.info(">>> [LLM Rank] 开始调用大模型进行精排 (Input: {}, Target: {})...", candidates.size(), target);
        long start = System.currentTimeMillis();

        try {
            // 构造精简 JSON 给 LLM
            List<Map<String, Object>> minifiedItems = new ArrayList<>();
            for (int i = 0; i < candidates.size(); i++) {
                minifiedItems.add(Map.of(
                        "id", i,
                        "title", candidates.get(i).getTitle(),
                        "info", candidates.get(i).getDescription() != null ? candidates.get(i).getDescription() : ""
                ));
            }

            PromptTemplate template = promptLoader.load(properties.getFilter().getRankPrompt());
            Prompt prompt = template.create(Map.of(
                    "keywords", String.join(" ", keywords),
                    "search_type", type,
                    "target_count", String.valueOf(target),
                    "candidates_json", objectMapper.writeValueAsString(minifiedItems)
            ));

            ChatResponse response = deepSeekModel.call(prompt);
            long tokens = response.getMetadata().getUsage().getTotalTokens(); //计算消耗的token

            String jsonRes = response.getResult().getOutput().getContent();

            logService.logAction(userId, taskId, "FilterAgent:LLMRank",
                    "CandidatesCount: " + candidates.size() + " | Output: " + jsonRes,
                    System.currentTimeMillis() - start, tokens);

            logger.info(">>> [LLM Rank] 模型响应耗时: {}ms", System.currentTimeMillis() - start);

            // 解析 ID 列表 [1, 4, 5] 检索结果的序号
            List<Integer> selectedIds = objectMapper.readValue(cleanJson(jsonRes), new TypeReference<List<Integer>>() {});

            // 映射回对象
            List<SearchItem> finalResult = selectedIds.stream()
                    .filter(id -> id >= 0 && id < candidates.size())
                    .map(candidates::get)
                    .collect(Collectors.toList());

            logger.info(">>> [LLM Rank] 精排完成，最终输出: {} 条", finalResult.size());
            return finalResult;

        } catch (JsonProcessingException e) {
            logger.error("LLM 精排结果 JSON 解析失败", e);
            return new ArrayList<>();
        } catch (Exception e) {
            logger.error("LLM 精排失败，返回空列表以便触发兜底", e);
            return new ArrayList<>();
        }
    }

    // =================================================================
    // 根据类型决定调用视频爬虫还是电商爬虫
    // =================================================================
    private List<SearchItem> callCrawler(String type, List<String> keywords) {
        String query = String.join(" ", keywords);
        List<SearchItem> result;
        if ("VIDEO".equalsIgnoreCase(type)) {
            result = bilibiliTool.search(query);
        } else if ("KNOWLEDGE".equalsIgnoreCase(type)) {
            // 新增知乎分支
            result = zhihuTool.search(query);
        } else {
            // 默认走电商，这里替换为 当当 工具
            result = dangdangTool.search(query);
        }
        // 确保返回非 null 列表
        return result != null ? result : new ArrayList<>();
    }

    /**
     * 根据搜索类型返回对应的数据来源名称，用于过滤 RAG 结果
     */
    private String getExpectedSource(String type) {
        if ("VIDEO".equalsIgnoreCase(type)) return "Bilibili";
        if ("KNOWLEDGE".equalsIgnoreCase(type)) return "Zhihu";
        if ("COMMODITY".equalsIgnoreCase(type)) return "Dangdang";
        return null;
    }

    // 移除 ```json 标签和首尾空格，确保是合法的 JSON 数组
    private String cleanJson(String text) {
        if (text == null) return "[]";
        return text.replaceAll("```json", "").replaceAll("```", "").trim();
    }
}