package com.example.recommendagents.service;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.Serializable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import java.util.Set;

/**
 * 任务服务
 * 负责处理异步任务的提交、状态更新和查询
 */
@Service
public class TaskService {

    @Autowired private RabbitTemplate rabbitTemplate;
    @Value("${task.queue.search}") private String searchQueue;

    // 存储被取消的任务ID (使用并发Set防止多线程问题)
    private final Set<String> cancelledTasks = ConcurrentHashMap.newKeySet();

    private final Map<String, TaskResult> taskStore = new ConcurrentHashMap<>();

    // 更新任务状态
    public void updateTask(String taskId, String status, Object data) {
        // 如果任务已经被标记取消，则不再更新任何状态，防止覆盖"CANCELLED"状态
        if (cancelledTasks.contains(taskId)) {
            return;
        }
        taskStore.put(taskId, new TaskResult(status, data, System.currentTimeMillis()));
    }

    // 获取任务状态
    public TaskResult getTaskStatus(String taskId) {
        // 如果在取消列表中，直接返回取消状态
        if (cancelledTasks.contains(taskId)) {
            return new TaskResult("CANCELLED", "任务已终止", System.currentTimeMillis());
        }
        return taskStore.getOrDefault(taskId, new TaskResult("PROCESSING", null, System.currentTimeMillis()));
    }


    // 提交任务到 MQ
    public void submitSearchTask(String taskId, Long userId, String text, String img, String type) {
        // 初始化状态
        updateTask(taskId, "PROCESSING", "任务已提交");
        SearchPayload payload = new SearchPayload(taskId, userId, text, img, type);
        rabbitTemplate.convertAndSend(searchQueue, payload);
    }

    // 新增：标记任务取消
    public void cancelTask(String taskId) {
        cancelledTasks.add(taskId);
        // 强制覆盖当前状态
        taskStore.put(taskId, new TaskResult("CANCELLED", "用户手动终止", System.currentTimeMillis()));
    }

    // 新增：检查是否取消
    public boolean isCancelled(String taskId) {
        return cancelledTasks.contains(taskId);
    }


    // DTOs
    public record SearchPayload(String taskId, Long userId, String text, String img, String type) implements Serializable {}

    public record TaskResult(String status, Object data, long timestamp) implements Serializable {}
}