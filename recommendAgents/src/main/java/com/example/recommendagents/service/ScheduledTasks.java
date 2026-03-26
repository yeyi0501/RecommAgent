package com.example.recommendagents.service;

import com.example.recommendagents.model.DomainModels.SearchItem;
import com.example.recommendagents.service.tool.HotTopicTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

@Component
@EnableScheduling
public class ScheduledTasks {

    private static final Logger logger = LoggerFactory.getLogger(ScheduledTasks.class);

    @Autowired private HotTopicTool hotTopicTool;
    @Autowired private RagService ragService;

    // 每天凌晨3点预热
    @Scheduled(cron = "0 0 3 * * ?")
    public void dailyWarmUp() {
        logger.info("=== [Scheduled] 开始每日预热 ===");
        try {
            List<SearchItem> hotItems = hotTopicTool.fetchHotItems(40);
            ragService.saveToVectorDb(hotItems);
            logger.info("=== [Scheduled] 预热完成，入库 {} 条 ===", hotItems.size());
        } catch (Exception e) {
            logger.error("预热失败", e);
        }
    }

    // 每周日凌晨4点清洗
    @Scheduled(cron = "0 0 4 ? * SUN")
    public void weeklyCleanup() {
        logger.info("=== [Scheduled] 开始数据清洗 ===");
        String[] seeds = {"手机", "电脑", "衣服", "视频", "教程", "推荐"};
        List<String> idsToDelete = new ArrayList<>();

        for (String seed : seeds) {
            List<Document> docs = ragService.getStore().similaritySearch(
                    SearchRequest.query(seed).withTopK(50).withSimilarityThreshold(0.1)
            );

            for (Document doc : docs) {
                String url = (String) doc.getMetadata().get("url");
                if (!isUrlValid(url)) {
                    idsToDelete.add(doc.getId());
                }
            }
        }

        if (!idsToDelete.isEmpty()) {
            ragService.deleteDocuments(idsToDelete);
        }
        logger.info("=== [Scheduled] 清洗完成，删除 {} 条失效数据 ===", idsToDelete.size());
    }

    private boolean isUrlValid(String urlStr) {
        if (urlStr == null || urlStr.length() < 10) return false;
        try {
            URL url = new URL(urlStr);
            HttpURLConnection huc = (HttpURLConnection) url.openConnection();
            huc.setRequestMethod("HEAD");
            huc.setRequestProperty("User-Agent", "Mozilla/5.0");
            huc.setConnectTimeout(3000);
            huc.setReadTimeout(3000);
            return huc.getResponseCode() != 404;
        } catch (Exception e) {
            return true; // 异常暂不删除
        }
    }
}