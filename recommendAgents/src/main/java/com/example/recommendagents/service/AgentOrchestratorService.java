package com.example.recommendagents.service;

import com.example.recommendagents.agent.FilterAgent;
import com.example.recommendagents.agent.KeywordAgent;
import com.example.recommendagents.model.DomainModels.SearchItem;
import com.example.recommendagents.model.SearchRecord;
import com.example.recommendagents.repository.SearchHistoryRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;

/**
 * 核心：Agent 协调服务，是系统的核心编排器
 * 负责协调不同 Agent 的执行流程，整合搜索结果
 */
@Service
public class AgentOrchestratorService {
    private static final Logger logger = LoggerFactory.getLogger(AgentOrchestratorService.class);

    @Autowired private KeywordAgent keywordAgent;
    @Autowired private FilterAgent filterAgent;
    @Autowired private TaskService taskService;
    @Autowired private SearchHistoryRepository historyRepo;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RedisTemplate<String, Object> redisTemplate;


    /**
     * 搜索任务入口
     * 协调不同 Agent 执行搜索流程，整合结果
     */
    public void executeSearchTask(String taskId, Long userId, String text, String img, String type) {
        try {
            // [Check 1] 任务开始前检查
            if (taskService.isCancelled(taskId)) {
                logger.info("🛑 [Orchestrator] 任务 {} 已取消，停止执行", taskId);
                return;
            }

            logger.info("🚀 [链路启动] TaskId: {} | User: {} | Type: {}", taskId, userId, type);

            // --- 搜索结果缓存  ---
            // 仅当纯文本搜索时使用缓存 (图片 Hash 代价较大且不稳定，暂不缓存)
            String cacheKey = null;
            if (img == null && text != null && !text.isBlank()) {
                // 对 Query 进行 MD5，防止 Key 过长或包含非法字符
                String queryHash = DigestUtils.md5DigestAsHex(text.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
                cacheKey = "CACHE:SEARCH:" + type + ":" + queryHash;

                @SuppressWarnings("unchecked")
                List<SearchItem> cachedResults = (List<SearchItem>) redisTemplate.opsForValue().get(cacheKey);

                if (cachedResults != null && !cachedResults.isEmpty()) {
                    logger.info("⚡ [链路] 命中缓存，直接返回");

                    // 这里的策略是：缓存命中也视为一次新的搜索，需要入库，标记为 hasRead=false (未读)
                    saveToHistorySafe(userId, text, type, "CACHE_HIT", cachedResults);

                    taskService.updateTask(taskId, "COMPLETED", cachedResults);
                    return; // 命中即返回
                }
            }

            // --- 正常流程  ---
            // 1. Keyword Agent (首次调用，做多模态输入的关键词提取)
            taskService.updateTask(taskId, "PROCESSING", "正在分析需求并融合画像...");
            List<String> keywords = keywordAgent.process(userId, taskId, text, img, type);

            // [Check 2] KeywordAgent 耗时较长，回来后再检查一次
            if (taskService.isCancelled(taskId)) return;

            // 2. Filter Agent (内部包含减词重试逻辑)
            taskService.updateTask(taskId, "PROCESSING", "正在全网检索并精排...");
            List<SearchItem> results = filterAgent.execute(taskId, userId, keywords, type);

            // 结果为空时的处理链路
            if (results.isEmpty()) {
                logger.warn(">>> [Orchestrator] Level 1 检索无结果，触发 Keyword 重新生成 ...");
                taskService.updateTask(taskId, "PROCESSING", "AI发现结果相关度低，正在重构搜索策略...");

                // 2.1 Keyword Agent (二次调用，做反思与重生成)
                List<String> newKeywords = keywordAgent.regenerate(userId, taskId, keywords, type);

                // 优化：如果新词和旧词完全一样，说明 AI 也想不出更好的词了，没必要再去跑一遍爬虫
                if (new HashSet<>(newKeywords).equals(new HashSet<>(keywords))) {
                    logger.info("🛑 [Orchestrator] 新生成关键词未变化，跳过重试，直接结束");
                    // 此时 results 依然为空，会触发下面的无结果异常
                }else{
                    // 2.2 Filter Agent (二次调用，再次执行筛选逻辑)
                    results = filterAgent.execute(taskId, userId, newKeywords, type);

                    //  2.3 结果仍为空时的处理链路
                    if (results.isEmpty()) {
                        logger.warn(">>> [Orchestrator] 重新检索仍无结果，触发强制兜底...");
                        taskService.updateTask(taskId, "PROCESSING", "AI正在进行全网兜底搜索...");

                        // 2.4 Filter Agent (兜底，强制返回粗排的 Top 6)
                        results = filterAgent.executeForceFallback(userId, taskId, newKeywords, type);
                    }
                    // 2.4 更新最终使用的关键词
                    keywords = newKeywords;
                }
            }

            // [Check 3] FilterAgent (包含爬虫) 最耗时，入库前必须检查
            // 如果此时取消，直接丢弃结果，不入库
            if (taskService.isCancelled(taskId)) {
                logger.info("🛑 [Orchestrator] 任务 {} 在结果入库前被取消，丢弃结果", taskId);
                return;
            }

            // 如果最终还是空，抛出特定异常，让 handleException 处理
            if (results.isEmpty()) {
                throw new RuntimeException("NO_RESULT");
            }

            // 3. 写入搜索缓存 (30分钟)
            if (cacheKey != null) {
                redisTemplate.opsForValue().set(cacheKey, results, Duration.ofMinutes(30));
            }

            // 4. 写入 MySQL 数据库 (持久化)
            // 这步操作会触发前端的未读消息红点
            String keywordsStr = String.join(" ", keywords);
            saveToHistorySafe(userId, (text != null ? text : "[图片搜索]"), type, keywordsStr, results);
            logger.info(">>> 搜索结果已入库，Items: {}", results.size());

            // 5. 任务完成
            logger.info("🏁 [链路结束] 任务完成");
            taskService.updateTask(taskId, "COMPLETED", results);

        } catch (Exception e) {
            // 如果是因为取消导致的线程中断，不需要记录 Error
            if (taskService.isCancelled(taskId)) {
                logger.info("🛑 [Orchestrator] 任务 {} 在异常处理中确认已取消", taskId);
                return;
            }
            // 捕获所有 Exception，统一交给 handleException 处理
            // 并打印日志，防止异常被吞
            logger.warn("❌ [链路异常]", e);
            handleException(taskId, e);
        }
    }

    // 独立的、安全的保存方法
    private void saveToHistorySafe(Long userId, String query, String type, String aiKeywords, List<SearchItem> results) {
        try {
            SearchRecord record = new SearchRecord();
            record.setUserId(userId);
            record.setQuery(query);
            record.setSearchType(type);
            record.setAiKeywords(aiKeywords);
            record.setResultJson(objectMapper.writeValueAsString(results));
            record.setHasRead(false);

            historyRepo.save(record);
            logger.info("💾 [持久化] 搜索记录已保存至 MySQL");
        } catch (Exception e) {
            // 仅打印错误，不抛出异常，防止阻断主流程
            logger.error("❌ [持久化失败] 无法保存搜索记录: " + e.getMessage());
        }
    }


    /**
     *  处理任务异常的统一方法
     */
    private void handleException(String taskId, Exception e) {
        String msg = e.getMessage();
        if (msg == null) msg = "";

        // 使用 contains 匹配，根据不同情况打印不同的异常日志
        if (msg.contains("CLARIFICATION_NEEDED")) {
            logger.warn(">>> [HandleException] 触发澄清流程，通知前端 (TaskId: {})", taskId);
            taskService.updateTask(taskId, "NEEDS_CLARIFICATION", "AI发现您的文字描述与图片内容存在冲突，请补充说明您的具体需求。");
        } else if (msg.contains("NO_RESULT") || msg.contains("NO_RESULT_PROMPT_USER")) {
            logger.warn(">>> [HandleException] 无结果通知 (TaskId: {})", taskId);
            taskService.updateTask(taskId, "NO_RESULT", "未找到符合条件的结果。");
        } else {
            logger.error("Search Task Error (TaskId: {})", taskId, e);
            taskService.updateTask(taskId, "ERROR", "系统异常: " + msg);
        }
    }

}