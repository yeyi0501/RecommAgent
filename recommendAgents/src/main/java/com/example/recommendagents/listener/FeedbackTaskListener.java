package com.example.recommendagents.listener;

import com.example.recommendagents.agent.OptimizationAgent;
import com.example.recommendagents.model.DomainModels.SearchItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.Serializable;
import java.util.List;

@Component
public class FeedbackTaskListener {

    private static final Logger logger = LoggerFactory.getLogger(FeedbackTaskListener.class);

    @Autowired
    private OptimizationAgent optimizationAgent;

    // 监听反馈队列
    @RabbitListener(queues = "${task.queue.feedback}")
    public void handleFeedback(FeedbackPayload payload) {
        logger.info(">>> 收到用户反馈: User={}, Liked={}, Disliked={}",
                payload.userId,
                payload.likedItems != null ? payload.likedItems.size() : 0,
                payload.dislikedItems != null ? payload.dislikedItems.size() : 0);

        try {
            optimizationAgent.processFeedback(payload.userId, payload.likedItems, payload.dislikedItems);
        } catch (Exception e) {
            logger.error("处理反馈失败", e);
        }
    }

    // DTO for MQ Message
    public static class FeedbackPayload implements Serializable {
        public Long userId;
        public List<SearchItem> likedItems;
        public List<SearchItem> dislikedItems;

        public FeedbackPayload() {}
        public FeedbackPayload(Long userId, List<SearchItem> liked, List<SearchItem> disliked) {
            this.userId = userId;
            this.likedItems = liked;
            this.dislikedItems = disliked;
        }
    }
}
