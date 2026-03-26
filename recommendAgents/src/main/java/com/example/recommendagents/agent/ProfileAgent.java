package com.example.recommendagents.agent;

import com.example.recommendagents.config.AgentProperties;
import com.example.recommendagents.model.DomainModels.*;
import com.example.recommendagents.repository.*;
import com.example.recommendagents.service.AgentLogService;
import com.example.recommendagents.service.TokenUsageService;
import com.example.recommendagents.service.UserProfileService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptionsBuilder;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import com.example.recommendagents.service.PromptLoader;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Service
public class ProfileAgent {

    private static final Logger logger = LoggerFactory.getLogger(ProfileAgent.class);

    @Autowired private AgentProperties properties;
    @Autowired private UserProfileService profileService;

    @Autowired private ProfileCandidateRepository candidateRepo;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ResourceLoader resourceLoader;
    @Autowired private PromptLoader promptLoader;

    @Autowired private TokenUsageService tokenService;
    @Autowired private AgentLogService logService;

    // 分别注入两个模型
    @Autowired @Qualifier("openAiChatModel") private ChatModel deepSeekModel;
    @Autowired @Qualifier("qwenTextChatModel") private ChatModel qwenModel;


    /**
     * 核心功能 : 生成 A/B 两版用户画像
     * 触发条件：Controller 层判断问卷完成(23题)后调用此方法
     * 重试限制：round > 3 时抛出异常，由 Controller 捕获并引导用户去 history 接口选择
     */
    public List<ProfileCandidate> generateCandidates(Long userId, List<QuestionnaireSubmission.Answer> answers, int round, String dissatisfiedReason) {
        // 校验重试限制
        if (round > properties.getProfile().getRetryLimit()) {
            throw new RuntimeException("MAX_RETRY_REACHED");
        }

        // 1. 准备上下文
        String context = answers.stream()
                .map(a -> a.getQuestionText() + ": " + a.getSelectedOption())
                .collect(Collectors.joining("\n"));

        // 2. 自适应调整逻辑
        // 如果用户有不满意原因，构造修正指令
        String correctionInstruction = (dissatisfiedReason != null && !dissatisfiedReason.isBlank())
                ? "不满意原因：" + dissatisfiedReason
                : "无";
        CompletableFuture<ProfileCandidate> taskA = CompletableFuture.supplyAsync(() ->
                generateVersion(userId, round, "A", context, correctionInstruction, deepSeekModel, properties.getProfile().getPromptPathA(), 0.4)
        );
        CompletableFuture<ProfileCandidate> taskB = CompletableFuture.supplyAsync(() ->
                generateVersion(userId, round, "B", context, correctionInstruction, qwenModel, properties.getProfile().getPromptPathB(), 0.6)
        );

        return candidateRepo.saveAll(List.of(taskA.join(), taskB.join()));
    }


    private ProfileCandidate generateVersion(Long userId, int round, String type, String context, String instruction,
                                             ChatModel model, String promptPath, double temp) {
        long start = System.currentTimeMillis();
        try {
            // 加载 Prompt 模板（从缓存获取，线程安全）
            PromptTemplate template = promptLoader.load(promptPath);
            Prompt basePrompt = template.create(Map.of(
                    "context", context,
                    "correction_instruction", instruction
            ));

            // 附加 ChatOptions (温度等参数)
            Prompt prompt = new Prompt(basePrompt.getInstructions(),
                    ChatOptionsBuilder.builder().withTemperature((float)temp).build());

            // 获取 Response 对象以记录 Token消耗
            ChatResponse response = model.call(prompt);
            long tokens = response.getMetadata().getUsage().getTotalTokens();
            tokenService.record(response.getMetadata().getUsage());

            // 调用模型
            String jsonRes = response.getResult().getOutput().getContent();

            logService.logAction(userId, "PROF-GEN-" + round, "ProfileAgent:Generate-" + type,
                    "ContextLength: " + context.length() + " | Output: " + jsonRes,
                    System.currentTimeMillis() - start, tokens);

            String cleanedJson = cleanJson(jsonRes);
            JsonNode root = objectMapper.readTree(cleanJson(jsonRes));

            // 构建对象
            ProfileCandidate pc = new ProfileCandidate();
            pc.setUserId(userId);
            pc.setRound(round);
            pc.setModelType(type); // "A" or "B"
            pc.setSummary(root.path("summary").asText());
            pc.setKeywordsJson(cleanedJson); // 保存完整结构

            return pc;

        } catch (Exception e) {
            logger.error("生成画像失败 [Type {}]: {}", type, e.getMessage());
            // 失败时返回空对象防止阻塞整体流程
            ProfileCandidate errorPc = new ProfileCandidate();
            errorPc.setUserId(userId);
            errorPc.setRound(round);
            errorPc.setModelType(type + "_ERROR");
            errorPc.setSummary("生成失败，请重试");
            errorPc.setKeywordsJson("{}");
            return errorPc;
        }
    }

    /**
     * 核心功能 : 用户选择逻辑
     * 将 Table 2 (ProfileCandidate) 的选中项同步到 Table 1 (UserProfile)
     */
    public UserProfile activateProfile(Long userId, String candidateId) {
        List<ProfileCandidate> oldSelections = candidateRepo.findByUserIdAndHasSelectedTrue(userId);
        if (oldSelections != null && !oldSelections.isEmpty()) {
            for (ProfileCandidate old : oldSelections) {
                old.setHasSelected(false);
            }
            candidateRepo.saveAll(oldSelections);
            logger.info(">>> 已清除用户 {} 的 {} 个旧画像选中状态", userId, oldSelections.size());
        }
        // 2. 激活新画像
        ProfileCandidate candidate = candidateRepo.findById(candidateId)
                .orElseThrow(() -> new RuntimeException("Candidate not found"));

        candidate.setHasSelected(true);
        candidateRepo.save(candidate);

        // 3. 更新 UserProfile 表
        UserProfile profile = profileService.getProfile(userId);
        if (profile == null) profile = new UserProfile();

        profile.setUserId(userId);
        profile.setSummary(candidate.getSummary());
        try {
            JsonNode root = objectMapper.readTree(candidate.getKeywordsJson());
            profile.setCommonKeywords(sanitizeMap(root.path("common")));
            profile.setEcommerceKeywords(sanitizeMap(root.path("ecommerce")));
            profile.setVideoKeywords(sanitizeMap(root.path("video")));
            profile.setArticleKeywords(sanitizeMap(root.path("article")));
        } catch (Exception e) {
            logger.error("解析 Candidate JSON 异常", e);
        }

        return profileService.saveProfile(profile);
    }


    /**
     * 替换负样本共同的关键词
     * 当超过三个负样本的第一关键词都是同一个时触发，替换该关键词
     */
    public void refineByNegative(Long userId, String badKeyword) {
        UserProfile profile = profileService.getProfile(userId);
        if (profile == null) return;

        Map<String, Double> targetMap = findMapContaining(profile, badKeyword);
        if (targetMap == null) return;

        // 识别当前处理的垂域名称，用于 Prompt 上下文
        String domainName = getDomainName(profile, targetMap);

        long start = System.currentTimeMillis();
        logger.info(">>> [ProfileRefine] 移除负面关键词: {} (Domain: {})", badKeyword, domainName);
        targetMap.remove(badKeyword);

        try {
            PromptTemplate template = promptLoader.load("classpath:prompts/profile/refine.st");
            Prompt prompt = template.create(Map.of(
                    "bad_keyword", badKeyword,
                    "domain", domainName,
                    "summary", profile.getSummary()
            ));

            ChatResponse response = deepSeekModel.call(prompt);
            long tokens = response.getMetadata().getUsage().getTotalTokens();
            tokenService.record(response.getMetadata().getUsage());

            String replacement = response.getResult().getOutput().getContent().trim();
            replacement = replacement.replaceAll("[。.]", "");

            logService.logAction(userId, "PROF-REFINE", "ProfileAgent:Refine",
                    "Bad: " + badKeyword + " | New: " + replacement,
                    System.currentTimeMillis() - start, tokens);

            targetMap.put(replacement, 1.0);
            logger.info(">>> [ProfileRefine] 生成替换关键词: {}", replacement);

        } catch (Exception e) {
            logger.error("替换词生成失败", e);
        }

        profileService.saveProfile(profile);
    }


    /**
     * 替换低权重关键词
     * 当某个关键词权重过低时触发，结合 Summary 生成一个新的关键词替换它
     */
    public void replaceLowWeightKeyword(Long userId, String badKeyword) {
        UserProfile profile = profileService.getProfile(userId);
        if (profile == null) return;

        Map<String, Double> targetMap = findMapContaining(profile, badKeyword);
        if (targetMap == null) return;

        String domainName = getDomainName(profile, targetMap);

        logger.info(">>> [ProfileAgent] 触发关键词替换逻辑: 淘汰 '{}' (UserId: {})", badKeyword, userId);
        long start = System.currentTimeMillis();

        // 1. 移除旧词
        targetMap.remove(badKeyword);

        try {
            PromptTemplate template = promptLoader.load("classpath:prompts/profile/refine.st");
            Prompt prompt = template.create(Map.of(
                    "bad_keyword", badKeyword,
                    "domain", domainName,
                    "summary", profile.getSummary() != null ? profile.getSummary() : "用户无详细描述"
            ));

            ChatResponse response = deepSeekModel.call(prompt);
            long tokens = response.getMetadata().getUsage().getTotalTokens();
            tokenService.record(response.getMetadata().getUsage());

            String replacement = response.getResult().getOutput().getContent().trim();
            replacement = replacement.replaceAll("[。.,，\"']", "").trim();

            if (!replacement.isBlank() && !targetMap.containsKey(replacement)) {
                targetMap.put(replacement, 1.0);
                logService.logAction(userId, "PROF-REPLACE-" + System.currentTimeMillis(), "ProfileAgent:ReplaceKeyword",
                        "Removed: " + badKeyword + " | Added: " + replacement,
                        System.currentTimeMillis() - start, tokens);
            }

        } catch (Exception e) {
            logger.error("关键词替换失败", e);
        }

        profileService.saveProfile(profile);
    }

    // === 辅助方法 ===
    private Map<String, Double> findMapContaining(UserProfile p, String kw) {
        if (p.getCommonKeywords() != null && p.getCommonKeywords().containsKey(kw)) return p.getCommonKeywords();
        if (p.getEcommerceKeywords() != null && p.getEcommerceKeywords().containsKey(kw)) return p.getEcommerceKeywords();
        if (p.getVideoKeywords() != null && p.getVideoKeywords().containsKey(kw)) return p.getVideoKeywords();
        if (p.getArticleKeywords() != null && p.getArticleKeywords().containsKey(kw)) return p.getArticleKeywords();
        return null;
    }

    private String getDomainName(UserProfile p, Map<String, Double> map) {
        if (map == p.getCommonKeywords()) return "通用属性(性格/身份)";
        if (map == p.getEcommerceKeywords()) return "电商消费偏好";
        if (map == p.getVideoKeywords()) return "视频娱乐偏好";
        if (map == p.getArticleKeywords()) return "文章阅读偏好";
        return "通用";
    }

    private Map<String, Double> sanitizeMap(JsonNode node) {
        Map<String, Double> safeMap = new HashMap<>();
        if (node == null || node.isMissingNode()) return safeMap;

        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                safeMap.put(field.getKey(), parseValueAsDouble(field.getValue()));
            }
        }
        else if (node.isArray()) {
            for (JsonNode item : node) {
                if (item.isTextual()) safeMap.put(item.asText(), 1.0);
                else if (item.isObject()) {
                    String k = item.has("name") ? item.get("name").asText() :
                            item.has("keyword") ? item.get("keyword").asText() : null;
                    if (k != null) safeMap.put(k, 1.0);
                }
            }
        }
        return safeMap;
    }

    private double parseValueAsDouble(JsonNode valNode) {
        if (valNode == null) return 1.0;
        if (valNode.isNumber()) return valNode.asDouble();
        try { return Double.parseDouble(valNode.asText().trim()); } catch (Exception e) { return 1.0; }
    }

    private String cleanJson(String text) {
        if (text == null) return "{}";
        return text.replaceAll("```json", "").replaceAll("```", "").trim();
    }
}