package com.example.recommendagents.model;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DomainModels {

    // === 1. 用户基础表 ===
    @Entity
    @Table(name = "users")
    @Data
    public static class User {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Column(unique = true, nullable = false)
        private String username;
        private String password;
    }

    // === 2: 最终确定的用户画像 (ProfileAgent 产出) ===
    @Entity
    @Table(name = "user_profiles")
    @Data
    public static class UserProfile {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;

        @Column(unique = true)
        private Long userId;

        @Column(columnDefinition = "TEXT")
        private String summary; // 总结性描述

        // 1. 通用属性
        // 包含：年龄段、职业/身份、城市等级/地区、性别倾向等
        // 作为所有搜索场景的基础底座
        @Convert(converter = JsonMapConverter.class)
        @Column(columnDefinition = "TEXT")
        private Map<String, Double> commonKeywords = new HashMap<>();

        // 2. 电商垂域：消费决策特征
        // 包含：消费观（性价比vs品质）、审美风格、品牌偏好、价格敏感度等
        // 作用：仅在电商搜索时激活
        @Convert(converter = JsonMapConverter.class)
        @Column(columnDefinition = "TEXT")
        private Map<String, Double> ecommerceKeywords = new HashMap<>();

        // 3. 视频垂域：内容娱乐特征
        // 包含：视频时长偏好、题材兴趣、UP主风格偏好、观看时段习惯等
        // 作用：仅在视频搜索时激活
        @Convert(converter = JsonMapConverter.class)
        @Column(columnDefinition = "TEXT")
        private Map<String, Double> videoKeywords = new HashMap<>();

        // 4. 文章/知识垂域：认知与阅读特征
        // 包含：关注话题、阅读深度（浅显vs深度）、知识领域、职业发展关注点等
        // 作用：仅在知乎文章搜索时激活
        @Convert(converter = JsonMapConverter.class)
        @Column(columnDefinition = "TEXT")
        private Map<String, Double> articleKeywords = new HashMap<>();

        private LocalDateTime updatedAt = LocalDateTime.now();
    }

    // === 3: 历史候选画像 (A/B 生成过程中的中间态) ===
    @Entity
    @Table(name = "profile_candidates")
    @Data
    public static class ProfileCandidate {
        @Id @GeneratedValue(strategy = GenerationType.UUID)
        private String id;

        private Long userId;
        private Integer round; // 第几轮生成 (1, 2, 3)
        private String modelType; // "A" (DeepSeek) or "B" (Qwen)

        @Column(columnDefinition = "TEXT")
        private String summary;

        @Column(columnDefinition = "TEXT")
        private String keywordsJson; // 暂存 JSON 字符串

        private boolean hasSelected = false; // 用户是否最终选择了这个
        private LocalDateTime createdAt = LocalDateTime.now();
    }

    // === 4: 搜索约束 (KeywordAgent -> FilterAgent) ===
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class SearchConstraints implements Serializable {
        private Double minPrice;
        private Double maxPrice;
        private Double minDuration; // 分钟
        private Double maxDuration;
        private boolean hasConstraint; // 标记是否提取到了约束
    }

    // === 5: 搜索结果 ===
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class SearchItem implements Serializable {
        private String title;
        private String description;
        private String url;
        private double priceOrDuration;
        private String source; // dangdang / Bilibili / zhihu
        private double relevanceScore;
    }

    // === 6: 问卷提交 ===
    @Data
    public static class QuestionnaireSubmission {
        private Long userId;
        private List<Answer> answers;
        @Data public static class Answer {
            private String questionText;
            private String selectedOption;
        }
    }

    // ===  7： Agent 行为日志 (用于全链路监控) ===
    @Entity
    @Table(name = "agent_action_logs")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AgentActionLog {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
        private Long userId;
        private String actionType; // e.g. "KeywordAgent:process"
        @Column(columnDefinition = "TEXT") private String content;
        private LocalDateTime timestamp = LocalDateTime.now();

        // 监控指标
        private Long executionTimeMs;
        private String traceId;
        private Long tokenCost;

        public AgentActionLog(Long userId, String actionType, String content) {
            this.userId = userId;
            this.actionType = actionType;
            this.content = content;
            this.timestamp = LocalDateTime.now();
        }
    }

    // === 8. 问卷题目实体 (QuestionBankService 依赖) ===
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Question {
        private int id;
        private String category;
        private String text;
        private List<String> options;
    }

    // === 9. 认证相关 DTO (Controller 依赖) ===
    @Data
    public static class AuthRequest {
        private String username;
        private String password;
    }

    @Data
    @AllArgsConstructor
    public static class AuthResponse {
        private String token;
        private Long userId;
        private String username;
        private boolean hasProfile;
    }

}