package com.example.recommendagents.controller;

import com.example.recommendagents.agent.ProfileAgent;
import com.example.recommendagents.listener.FeedbackTaskListener;
import com.example.recommendagents.model.DomainModels.*;
import com.example.recommendagents.model.SearchRecord;
import com.example.recommendagents.repository.ProfileCandidateRepository;
import com.example.recommendagents.repository.SearchHistoryRepository;
import com.example.recommendagents.service.FileStorageService;
import com.example.recommendagents.service.TaskService;
import com.example.recommendagents.service.UserProfileService;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v3")
public class AgentController {

    @Autowired private ProfileAgent profileAgent;
    @Autowired private TaskService taskService;
    @Autowired private FileStorageService fileStorage;
    @Autowired private ProfileCandidateRepository candidateRepo;
    @Autowired private UserProfileService profileService;

    // 历史记录仓库，用于未读计数
    @Autowired private SearchHistoryRepository historyRepo;

    // RabbitMQ 用于发送反馈
    @Autowired private RabbitTemplate rabbitTemplate;
    @Value("${task.queue.feedback}") private String feedbackQueue;


    // === 1. 画像生成 ===
    @PostMapping("/profile/generate")
    public List<ProfileCandidate> generateProfile(@RequestBody ProfileRequest req) {
        return profileAgent.generateCandidates(req.userId, req.answers, req.round, req.dissatisfiedReason);
    }

    // === 2. 画像选择 ===
    @PostMapping("/profile/select")
    public UserProfile selectProfile(@RequestParam Long userId, @RequestParam String candidateId) {
        return profileAgent.activateProfile(userId, candidateId);
    }

    // ============ 新增获取实时画像接口 ============
    // 前端通过此接口获取最新的权重数据，而不是使用 ProfileCandidate 里的历史快照
    @GetMapping("/profile")
    public UserProfile getActiveProfile(@RequestParam Long userId) {
        return profileService.getProfile(userId);
    }


    // === 3. 获取画像列表 ===
    @GetMapping("/profile/history")
    public List<ProfileCandidate> getCandidates(@RequestParam Long userId) {
        return candidateRepo.findByUserIdOrderByCreatedAtDesc(userId);
    }

    // === 4. 多模态检索接口 ===
    @PostMapping("/search")
    public String search(
            @RequestParam Long userId,
            @RequestParam(required = false) String text,
            @RequestParam(defaultValue = "COMMODITY") String type,
            @RequestParam(required = false) MultipartFile image
    ) {
        if ((text == null || text.isBlank()) && image == null) throw new RuntimeException("Empty Input");

        String taskId = UUID.randomUUID().toString();
        String filename = null;
        if (image != null) filename = fileStorage.store(image);
        taskService.submitSearchTask(taskId, userId, text, filename, type);
        return taskId;
    }

    // === 5. 轮询接口 ===
    @GetMapping("/task/status")
    public TaskService.TaskResult getTaskStatus(@RequestParam String taskId) {
        return taskService.getTaskStatus(taskId);
    }

    // === 6. 获取未读消息数量接口 ===
    @GetMapping("/user/unread-count")
    public long getUnreadCount(@RequestParam Long userId) {
        // 调用修复后的 Repository 方法
        return historyRepo.countByUserIdAndHasReadFalse(userId);
    }

    // === 7. 标记已读接口 ===
    @PostMapping("/user/mark-read")
    public void markAllRead(@RequestParam Long userId) {
        historyRepo.markAllAsRead(userId);
    }

    // === 8. 获取历史记录接口 ===
    @GetMapping("/user/history")
    public List<SearchRecord> getMyHistory(@RequestParam Long userId) {
        return historyRepo.findByUserIdOrderByCreatedAtDesc(userId);
    }

    // === 9. 用户反馈接口 ===
    @PostMapping("/feedback")
    public String feedback(@RequestBody FeedbackRequest req) {
        // 构造消息负载
        FeedbackTaskListener.FeedbackPayload payload = new FeedbackTaskListener.FeedbackPayload(
                req.userId, req.likedItems, req.dislikedItems
        );

        // 发送至 MQ
        rabbitTemplate.convertAndSend(feedbackQueue, payload);
        return "Feedback Received";
    }

    // === 10. 新增：取消检索接口 ===
    @PostMapping("/search/cancel")
    public String cancelSearch(@RequestParam String taskId, @RequestParam Long userId) {
        // 1. 标记任务状态为取消
        taskService.cancelTask(taskId);

        // 2. 立即插入一条空结果记录
        SearchRecord record = new SearchRecord();
        record.setUserId(userId);
        record.setQuery("用户手动终止检索");
        record.setSearchType("CANCELLED");
        record.setAiKeywords("终止");
        record.setResultJson("[]"); // 空结果
        record.setHasRead(true); // 用户自己点的，可以直接设为已读
        record.setCreatedAt(LocalDateTime.now());

        historyRepo.save(record);

        return "Cancelled";
    }


    // DTOs
    public record ProfileRequest(Long userId, List<QuestionnaireSubmission.Answer> answers, int round, String dissatisfiedReason) {}
    public record FeedbackRequest(Long userId, List<SearchItem> likedItems, List<SearchItem> dislikedItems) {}
}