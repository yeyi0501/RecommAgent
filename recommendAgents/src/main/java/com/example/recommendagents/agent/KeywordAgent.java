package com.example.recommendagents.agent;

import com.example.recommendagents.config.AgentProperties;
import com.example.recommendagents.model.DomainModels.*;
import com.example.recommendagents.service.AgentLogService;
import com.example.recommendagents.service.PromptLoader;
import com.example.recommendagents.service.TokenUsageService;
import com.example.recommendagents.service.UserProfileService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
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

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class KeywordAgent {

    private static final Logger logger = LoggerFactory.getLogger(KeywordAgent.class);

    @Autowired private AgentProperties properties;
    @Autowired private UserProfileService profileService;
    @Autowired private VisualAgent visualAgent;
    @Autowired private RedisTemplate<String, Object> redisTemplate;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ResourceLoader resourceLoader;
    @Autowired private PromptLoader promptLoader;
    @Autowired private TokenUsageService tokenService;
    @Autowired private AgentLogService logService;


    @Autowired @Qualifier("openAiChatModel") private ChatModel deepSeekModel;

    public List<String> process(Long userId, String taskId, String userText, String imageFilename, String searchType) {
        // 0. 输入校验，禁止文本需求和图像均为空
        if ((userText == null || userText.isBlank()) && (imageFilename == null)) {
            throw new RuntimeException("INPUT_EMPTY");
        }

        // 1. 分别去分析文本和图像 (Text & Visual)
        // 文本分析（如果文本需求为空没必要调用大模型去分析了）
        TextAnalysisResult textResult = (userText != null && !userText.isBlank())
                ? analyzeText(userId, taskId, userText, searchType) : null;

        // 视频分析（内部已区分 searchType）
        String visualResult = visualAgent.analyze(userId, imageFilename, searchType);

        // 2. 需求融合 (将文本和视频的内容进行融合，包含4条规则)
        FusionResult fusion = fuseIntents(textResult, visualResult, searchType);

        // 3. 检测到文本和图像的意图冲突 (如果融合后有冲突，需要用户澄清)
        if (fusion.isConflict) {
            logger.warn(">>> 意图冲突，类型: {}", searchType);
            throw new RuntimeException("CLARIFICATION_NEEDED");
        }

        // 4. 约束持久化 (如果有约束，缓存起来，30分钟过期)
        if (fusion.constraints != null && fusion.constraints.isHasConstraint()) {
            String key = "CTX:CONSTRAINT:" + taskId;
            redisTemplate.opsForValue().set(key, fusion.constraints, Duration.ofMinutes(30));
        }

        // 5. 关键词匹配与混合
        List<String> validNeedKeywords = fusion.keywords.stream().limit(3).collect(Collectors.toList());

        // 传入 searchType，混合时区分 画像维度
        return mixWithProfile(userId, validNeedKeywords, searchType);
    }


    // === 关键词重新生成逻辑（由编排器决定触发） ===
    public List<String> regenerate(Long userId, String taskId, List<String> oldKeywords, String searchType) {
        logger.info(">>> [KeywordAgent] 触发自我反思，重新生成关键词...");
        long start = System.currentTimeMillis();
        try {
            // 直接构造 Prompt，要求反思
            String instruction = String.format(
                    "你是一个搜索专家。上一轮使用的关键词 %s 在 %s 平台没有搜索到任何相关结果。\n" +
                            "请反思可能的原因（关键词太具体？太宽泛？生僻词？）。\n" +
                            "请生成一组新的、更通用的、更容易命中的关键词。\n" +
                            "只输出 JSON 数组格式，例如: [\"关键词1\", \"关键词2\"]",
                    oldKeywords, ("VIDEO".equals(searchType) ? "视频网站" : "电商平台")
            );

            Prompt prompt = new Prompt(instruction);
            ChatResponse response = deepSeekModel.call(prompt);
            long tokens = response.getMetadata().getUsage().getTotalTokens(); // 计算token消耗用
            tokenService.record(response.getMetadata().getUsage());

            String json = response.getResult().getOutput().getContent();

            logService.logAction(userId, taskId, "KeywordAgent:Regenerate",
                    "Old: " + oldKeywords + " | New: " + json,
                    System.currentTimeMillis() - start, tokens); //记录Agent行为日志

            return objectMapper.readValue(cleanJson(json), new TypeReference<List<String>>() {});

        } catch (Exception e) {
            logger.error("关键词重生成失败，回退到原始词", e);
            return oldKeywords;
        }
    }


    // === 分析文本需求 ===
    private TextAnalysisResult analyzeText(Long userId, String taskId, String text, String searchType) {
        long start = System.currentTimeMillis();
        try {
            PromptTemplate template = promptLoader.load(properties.getKeyword().getTextAnalysisPrompt());
            Prompt prompt = template.create(Map.of(
                    "user_text", text,
                    "search_type", searchType
            ));

            ChatResponse response = deepSeekModel.call(prompt);
            long tokens = response.getMetadata().getUsage().getTotalTokens();
            tokenService.record(response.getMetadata().getUsage()); // 记录token消耗

            String json = response.getResult().getOutput().getContent();

            // 记录日志
            logService.logAction(userId, taskId, "KeywordAgent:TextAnalysis",
                    "Input: " + text + " | Output: " + json,
                    System.currentTimeMillis() - start, tokens);

            return objectMapper.readValue(cleanJson(json), TextAnalysisResult.class);
        } catch (Exception e) {
            logger.error("文本分析失败", e);
            // 兜底直接把用户原文输出
            return new TextAnalysisResult("NORMAL", List.of(text), null, null, null);
        }
    }


    // === 文本/图像需求融合 ===
    private FusionResult fuseIntents(TextAnalysisResult t, String v, String searchType) {
        FusionResult res = new FusionResult();

        // 规则 1: 单输入
        if (t == null && v != null) { res.keywords = split(v); return res; }
        if (v == null && t != null) {
            res.keywords = t.keywords;
            res.constraints = buildConstraints(t);
            return res;
        }

        // 规则 2: 文本是代词 -> 纯视觉
        if ("PRONOUN".equals(t.type)) {
            res.keywords = split(v);
            return res;
        }

        // 规则 3: 文本是约束 -> 关键词取视觉，约束取文本
        if ("CONSTRAINT".equals(t.type)) {
            res.keywords = split(v);
            res.constraints = buildConstraints(t);
            // 确保有约束标记
            if (res.constraints != null) res.constraints.setHasConstraint(true);
            return res;
        }

        // 规则 4: 文本和图像有冲突
        if (checkConflict(t, v, searchType)) { // 注入类型，区分电商和视频两个场景，冲突的情况可能不一致
            res.isConflict = true;
            return res;
        }

        // 默认: 融合关键词和视觉意图
        Set<String> merged = new LinkedHashSet<>();
        if (t.keywords != null) merged.addAll(t.keywords);
        if (v != null) merged.addAll(split(v));
        res.keywords = new ArrayList<>(merged);
        res.constraints = buildConstraints(t); // 可能包含部分约束

        return res;
    }


    // === 构建约束 ===
    private SearchConstraints buildConstraints(TextAnalysisResult t) {
        SearchConstraints c = new SearchConstraints();
        c.setMaxPrice(t.constraint_price);
        c.setMaxDuration(t.constraint_duration);
        c.setHasConstraint(t.constraint_price != null || t.constraint_duration != null);
        return c;
    }


    // === 冲突检测，用户判断当前文本和图像是否存在冲突 ===
    private boolean checkConflict(TextAnalysisResult t, String v, String searchType) {
        try {
            PromptTemplate template = promptLoader.load(properties.getKeyword().getConflictCheckPrompt());
            Prompt prompt = template.create(Map.of(
                    "text_intent", String.join(",", t.keywords),
                    "visual_intent", v,
                    "search_type", searchType
            ));

            ChatResponse response = deepSeekModel.call(prompt);
            tokenService.record(response.getMetadata().getUsage()); // 记录token消耗

            String json = response.getResult().getOutput().getContent();
            JsonNode root = objectMapper.readTree(cleanJson(json));
            return "CONFLICT".equalsIgnoreCase(root.path("status").asText());
        } catch (Exception e) {
            logger.error("意图冲突检测失败", e);
            // 防御性编程：记录警告，明确冲突检测不可靠
            logger.warn("冲突检测服务异常，无法判断是否存在意图冲突，默认按无冲突处理");
            return false;
        }
    }


    // === 混合画像的关键词，共同作为检索依据 ===
    private List<String> mixWithProfile(Long userId, List<String> needKeywords, String searchType) {
        if (needKeywords.isEmpty()) return needKeywords;

        UserProfile profile = profileService.getProfile(userId);
        if (profile == null) {
            return needKeywords;
        }

        // 1. 组装候选池：Common + Vertical
        Map<String, Double> candidatePool = new HashMap<>();

        // (1) 无论什么场景，通用属性（人口统计、身份）总是生效的
        if (profile.getCommonKeywords() != null) {
            candidatePool.putAll(profile.getCommonKeywords());
        }

        // (2) 根据场景注入垂域特征
        if ("VIDEO".equalsIgnoreCase(searchType)) {
            // 视频场景：注入视频偏好
            if (profile.getVideoKeywords() != null) candidatePool.putAll(profile.getVideoKeywords());
        } else if ("ARTICLE".equalsIgnoreCase(searchType) || "KNOWLEDGE".equalsIgnoreCase(searchType)) {
            // 文章场景 (知乎)：注入文章/知识偏好
            if (profile.getArticleKeywords() != null) candidatePool.putAll(profile.getArticleKeywords());
        } else {
            // 默认电商场景 (COMMODITY)：注入电商偏好
            if (profile.getEcommerceKeywords() != null) candidatePool.putAll(profile.getEcommerceKeywords());
        }

        if (candidatePool.isEmpty()) return needKeywords;

        int needCount = needKeywords.size();
        int mixCount = properties.getKeyword().getProfileMixRatio().getOrDefault(needCount, 2);

        // 从组装好的 candidatePool 中初选
        List<String> candidateProfileKeywords = selectProfileKeywords(candidatePool, mixCount);

        // LLM 分析
        return analyzeAndRank(needKeywords, candidateProfileKeywords, searchType);
    }


    // === 从画像中选择关键词 ===
    private List<String> selectProfileKeywords(Map<String, Double> weightedKeywords, int count) {
        return weightedKeywords.entrySet().stream()
                .sorted((e1, e2) -> {
                    int cmp = e2.getValue().compareTo(e1.getValue());
                    if (cmp == 0) return Math.random() > 0.5 ? 1 : -1;
                    return cmp;
                })
                .limit(count)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }


    // === 混合分析，让 LLM 定性分析关键词和需求的相关性，选择和需求相关的用户画像关键词 ===
    private List<String> analyzeAndRank(List<String> needs, List<String> candidates, String searchType) {
        try {
            PromptTemplate template = promptLoader.load(properties.getKeyword().getMixingPrompt());
            Prompt prompt = template.create(Map.of(
                    "need_keywords", String.join(", ", needs),
                    "profile_keywords", String.join(", ", candidates),
                    "search_type", searchType
            ));

            ChatResponse response = deepSeekModel.call(prompt);
            tokenService.record(response.getMetadata().getUsage()); // 记录token消耗

            String json = response.getResult().getOutput().getContent();
            List<WeightedKeyword> result = objectMapper.readValue(cleanJson(json), new TypeReference<List<WeightedKeyword>>() {});

            return result.stream().map(WeightedKeyword::getName).collect(Collectors.toList());

        } catch (Exception e) {
            logger.error("画像混合分析失败", e);
            List<String> fallback = new ArrayList<>(needs);
            fallback.addAll(candidates);
            return fallback;
        }
    }


    // === 内部类，文本分析结果 ===
    private static class TextAnalysisResult {
        public String type;
        public List<String> keywords;
        public Double constraint_price;
        public Double constraint_duration;
        public String constraint_desc;

        @Autowired private TokenUsageService tokenService;


        public TextAnalysisResult() {}
        public TextAnalysisResult(String t, List<String> k, Double p, Double dur, String d) {
            this.type = t; this.keywords = k; this.constraint_price = p; this.constraint_duration = dur; this.constraint_desc = d;
        }
    }


    // === 内部类，融合结果 ===
    private static class FusionResult {
        public List<String> keywords = new ArrayList<>();
        public SearchConstraints constraints;
        public boolean isConflict = false;
    }


    // === 内部类，加权关键词 ===
    private static class WeightedKeyword {
        private String name;
        private Double weight;
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Double getWeight() { return weight; }
        public void setWeight(Double weight) { this.weight = weight; }
    }


    // === 辅助方法，将字符串按空格分割 ===
    private List<String> split(String s) {
        if (s == null) return new ArrayList<>();
        return Arrays.stream(s.split("\\s+")).collect(Collectors.toList());
    }


    // === 辅助方法，清理 JSON 字符串 ===
    private String cleanJson(String text) {
        if (text == null) return "{}";
        return text.replaceAll("```json", "").replaceAll("```", "").trim();
    }
}