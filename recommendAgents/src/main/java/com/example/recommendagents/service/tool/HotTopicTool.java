package com.example.recommendagents.service.tool;

import com.example.recommendagents.model.DomainModels.SearchItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * 数据预热工具
 */
@Component
public class HotTopicTool {

    private static final Logger logger = LoggerFactory.getLogger(HotTopicTool.class);

    @Autowired private DangdangCommodityTool dangdangTool;
    @Autowired private BilibiliVideoTool bilibiliTool;

    private static final String[] HOT_COMMODITY_KEYWORDS = {
            "手机", "家电", "流行穿搭", "数码新品", "零食", "办公好物"
    };

    private static final String[] HOT_VIDEO_KEYWORDS = {
            "影视解说", "科技评测", "生活Vlog", "搞笑", "美食", "游戏"
    };

    public List<SearchItem> fetchHotItems(int count) {
        logger.info(">>> [HotTopicTool] 开始真实抓取热门数据 (Silent Mode)...");
        List<SearchItem> allItems = new ArrayList<>();
        Random rand = new Random();

        try {
            String cKey = HOT_COMMODITY_KEYWORDS[rand.nextInt(HOT_COMMODITY_KEYWORDS.length)];
            // true 表示强制无头
            allItems.addAll(dangdangTool.search(cKey, true));

            String vKey = HOT_VIDEO_KEYWORDS[rand.nextInt(HOT_VIDEO_KEYWORDS.length)];
            allItems.addAll(bilibiliTool.search(vKey, true));
        } catch (Exception e) {
            logger.error("抓取部分失败", e);
        }

        Collections.shuffle(allItems);
        if (allItems.size() > count) {
            return allItems.subList(0, count);
        }
        return allItems;
    }
}