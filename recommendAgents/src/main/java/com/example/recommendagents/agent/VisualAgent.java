package com.example.recommendagents.agent;

import com.example.recommendagents.service.AgentLogService;
import com.example.recommendagents.service.FileStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Media;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeTypeUtils;

import java.util.List;

@Service
public class VisualAgent {

    private static final Logger logger = LoggerFactory.getLogger(VisualAgent.class);

    @Autowired @Qualifier("visionChatModel") private ChatModel visionModel;
    @Autowired private FileStorageService storageService;
    @Autowired private AgentLogService logService;


    /**
     * 视觉模型：识别图片关键信息
     */
    public String analyze(Long userId,String filename, String searchType) {
        if (filename == null) return null;

        long start = System.currentTimeMillis();
        try {
            Resource image = storageService.loadAsResource(filename);
            // 校验资源是否存在且可读
            if (image == null || !image.exists() || !image.isReadable()) {
                logger.error("图片资源无效或不可读，文件名: {}", filename);
                return null;
            }

            String promptText;
            // 区分电商/视频场景
            if ("VIDEO".equalsIgnoreCase(searchType)) {
                promptText = """
                    场景：用户想搜索关于这张图片的视频。
                    请提取：
                    1. 画面主体（是什么？）
                    2. 风格/氛围（如：赛博朋克、古风、科技感、搞笑）
                    输出格式：主体 风格
                    """;
            } else {
                promptText = """
                        场景：用户想购买图中的商品。
                        请识别图片内容并提取搜索关键词，严格遵守以下规则：
                        1. 【商品品类】：必须放在输出的最前面（如：智能手机、连衣裙、办公椅）。
                        2. 【品牌/型号】：
                            - 仅在LOGO清晰或产品特征极具辨识度（如iPhone刘海屏）时输出。
                            - 如果无法确定品牌，请绝对不要瞎编，直接忽略此项。
                        3. 【核心特征】（根据品类动态调整）：
                            - 若是【数码/家电/硬货】：重点输出颜色、外观形态（如“曲面屏”、“超薄”），不要输出材质（如“塑料”、“金属”除非是核心卖点）。
                            - 若是【服装/家纺/布艺】：重点输出材质（如“羊毛”、“真丝”、“纯棉”）和版型/风格。
                            - 其他品类：输出最显著的视觉特征。
                        
                        输出格式：品类 品牌/型号 特征 (仅输出关键词，用空格分隔，不要包含“品类：”等前缀，再次强调，如果无法识别具体的品牌/型号，直接忽略品牌/型号这一项)
                        示例1：智能手机 华为Mate60 雅川青
                        示例2：毛衣 羊绒 米白色 宽松
                        示例3：马克杯 陶瓷 复古风
                        """;
            }

            UserMessage message = new UserMessage(promptText, List.of(new Media(MimeTypeUtils.IMAGE_PNG, image)));
            String result = visionModel.call(new Prompt(message)).getResult().getOutput().getContent();

            // 防御性编程：对视觉模型返回结果进行校验
            // 校验结果非空且格式正确
            if (result.isBlank()) {
                logger.error("视觉模型返回空结果，文件名: {}", filename);
                return null;
            }
            // 视频场景：需符合 "主体 风格" 格式（至少2个部分）
            if ("VIDEO".equalsIgnoreCase(searchType)) {
                String[] parts = result.split("\\s+");
                if (parts.length < 2) {
                    logger.error("视频场景结果格式错误，应为'主体 风格'，实际: {}", result);
                    return null;
                }
            } else {
                // 商品场景：需至少包含品类（至少1个部分）
                String[] parts = result.split("\\s+");
                if (parts.length < 1) {
                    logger.error("商品场景结果格式错误，至少需包含品类，实际: {}", result);
                    return null;
                }
            }

            logService.logAction(userId, "VISUAL-" + System.currentTimeMillis(), "VisualAgent:ImageAnalysis",
                    "Image: " + filename + " | Result: " + result,
                    System.currentTimeMillis() - start, 0); // 视觉模型暂不统计 Token


            logger.info(">>> [VisualAgent] Type: {}, Result: {}", searchType, result);
            return result;

        } catch (Exception e) {
            logger.error("Visual Analysis Failed: " + e.getMessage());
            return null;
        }
    }
}